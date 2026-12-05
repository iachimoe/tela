package tela.datastore

import org.apache.tika.mime.MediaType

import java.time.format.DateTimeFormatter
import java.time.{LocalDate, LocalDateTime, OffsetDateTime, ZoneOffset}
import java.util.GregorianCalendar
import org.eclipse.rdf4j.model.*
import org.eclipse.rdf4j.model.impl.{LinkedHashModel, SimpleValueFactory}
import org.eclipse.rdf4j.model.vocabulary.{GEO, RDF}
import tela.baseinterfaces.DataStoreConnection.*
import tela.baseinterfaces.{ComplexObject, DataType, MultiplicityStrategy, RDFObjectDefinition, SimpleObject}
import tela.datastore.MetadataMapper.*

import java.net.URI
import javax.xml.datatype.DatatypeFactory
import scala.jdk.CollectionConverters.*
import scala.math.BigDecimal.RoundingMode
import scala.util.Try

object MetadataMapper {
  private[datastore] val GeoCoordinatesLiteralType = GEO.WKT_LITERAL
  private[datastore] val OctetStreamContentType = "application/octet-stream"

  private val datatypeFactory = DatatypeFactory.newInstance

  private val Degrees = '°'
  private val Minutes = '\''
  private val Seconds = '\"'

  private[datastore] def gpsCoordsToWKTPoint(latitude: String, longitude: String): String = {
    val longitudeAsDecimal = coordinateAsDecimal(longitude)
    val latitudeAsDecimal = coordinateAsDecimal(latitude)
    s"POINT($longitudeAsDecimal $latitudeAsDecimal)"
  }

  // It seems that, if the coordinates are already in a decimal form, this will return the correct value as a decimal
  // I don't believe that this was tested for, but it seems that in practice we rely on it.
  private def coordinateAsDecimal(coordinate: String): BigDecimal = {
    val decimalValue = sumComponents(convertAllComponentsToDegrees(convertToDMSComponents(coordinate)))
    if (decimalValue.scale > 5) decimalValue.setScale(5, RoundingMode.HALF_UP) else decimalValue
  }

  private def sumComponents(components: Vector[BigDecimal]): BigDecimal = {
    if (components.head >= 0) components.sum else components.reduceLeft(_ - _)
  }

  private def convertAllComponentsToDegrees(components: Vector[BigDecimal]): Vector[BigDecimal] = {
    components.zipWithIndex.map { case (component: BigDecimal, index: Int) => component / math.pow(60, index) }
  }

  private def convertToDMSComponents(coordinate: String): Vector[BigDecimal] = {
    coordinate.split(Array(Degrees, Minutes, Seconds)).map(s => BigDecimal(s.trim)).take(3).toVector
  }
}

class MetadataMapper(private val genericMediaItemDataMapping: ComplexObject, private val dataMapping: Map[String, ComplexObject]) {
  private val valueFactory = SimpleValueFactory.getInstance()

  def convertMetadataToRDF(uri: String, maybeFileFormat: Option[String], metadata: Map[String, Vector[String]], textContent: Option[String], hash: String, filename: String): LinkedHashModel = {
    val fileFormat = maybeFileFormat.getOrElse(OctetStreamContentType)
    val combinedDataMapping = dataMapping.get(MediaType.parse(fileFormat).getBaseType.toString).map(mappingForMediaType => {
      ComplexObject(mappingForMediaType.objectType,
        mappingForMediaType.children ++
          genericMediaItemDataMapping.children.filterNot(mapping => mappingForMediaType.children.map(_._2).contains(mapping._2)))
    }).getOrElse(genericMediaItemDataMapping)

    val baseKeys = Vector(Some(DataLocationPredicateKey -> hash),
      Some(FileNamePredicateKey -> filename),
      Some(FileFormatPredicateKey -> fileFormat),
      textContent.map(TextContentPredicateKey -> _)
    ).flatten.toMap.view.mapValues(s => Vector(s)).toMap

    new LinkedHashModel(convertMetadataToRDF(valueFactory.createIRI(uri), combinedDataMapping, metadata ++ baseKeys).asJava)
  }

  private def findPropertyWithSplitMultiplicityStrategy(objectSpec: ComplexObject): Option[Vector[String]] = {
    objectSpec.children.collectFirst {
      case (uri, SimpleObject(properties, _, MultiplicityStrategy.Split)) => properties
    }
  }

  private def splitProperties(properties: Vector[String], metadata: Map[String, Vector[String]]): Vector[Map[String, Vector[String]]] = {
    properties.map(property => metadata.get(property).toVector.flatten.map(property -> Vector(_))).transpose.map(_.toMap)
  }

  private def convertMetadataToRDF(subject: Resource, objectSpec: ComplexObject, metadata: Map[String, Vector[String]]): Vector[Statement] = {
    def createChildObjectAttachedToParent(parentSubject: Resource,
                                          relationPredicate: URI,
                                          childObjectSpec: ComplexObject,
                                          metadata: Map[String, Vector[String]]) = {
      val subjectOfChildObject: BNode = valueFactory.createBNode()
      val childStatements = convertMetadataToRDF(subjectOfChildObject, childObjectSpec, metadata)

      if (childStatements.isEmpty)
        Vector.empty
      else
        valueFactory.createStatement(parentSubject, valueFactory.createIRI(relationPredicate.toString), subjectOfChildObject) +: childStatements
    }

    def generateStatementsForObjectDefinition(predicate: URI, objectDefinition: RDFObjectDefinition) = {
      objectDefinition match {
        case SimpleObject(properties, dataType, _) =>
          simpleObjectVectorAsLiterals(dataType, properties, metadata).map(literal => valueFactory.createStatement(subject, valueFactory.createIRI(predicate.toString), literal)).toVector
        case childObjectSpec: ComplexObject =>
          findPropertyWithSplitMultiplicityStrategy(childObjectSpec) match {
            case Some(properties) =>
              // Tricky to see what's going on here, but basically we convert a key with
              // multiple values into a Vector of identical keys, each with a single value.
              // Then for each item we create a child object.
              splitProperties(properties, metadata).flatMap(current => {
                createChildObjectAttachedToParent(subject, predicate, childObjectSpec, metadata ++ current)
              })
            case None =>
              createChildObjectAttachedToParent(subject, predicate, childObjectSpec, metadata)
          }
      }
    }

    val childStatements = objectSpec.children.flatMap {
      case (predicate, objectDefinition) => generateStatementsForObjectDefinition(predicate, objectDefinition)
    }

    //TODO There may be cases where a different type predicate is desired, so this should be configurable
    if (childStatements.isEmpty) Vector.empty
    else valueFactory.createStatement(subject, RDF.TYPE, valueFactory.createIRI(objectSpec.objectType.toString)) +: childStatements
  }

  private def simpleObjectVectorAsLiterals(dataType: DataType, properties: Vector[String], metadata: Map[String, Vector[String]]): Vector[Literal] = {
    dataType match {
      case DataType.DateTime => getUTCDateTimeLiteralsFromMetadata(metadata, properties)
      case DataType.Geo => getGeoLiteralsFromMetadata(metadata, properties)
      case DataType.Integer => literalsFromStrings(properties, metadata, _.toIntOption.map(valueFactory.createLiteral))
      case DataType.Bool => literalsFromStrings(properties, metadata, _.toBooleanOption.map(valueFactory.createLiteral))
      case DataType.Decimal => literalsFromStrings(properties, metadata, s => Try(BigDecimal(s)).toOption.map(bd => valueFactory.createLiteral(bd.bigDecimal)))
      case DataType.Text => literalsFromStrings(properties, metadata, s => Option(s).map(valueFactory.createLiteral))
    }
  }

  private def literalsFromStrings(properties: Vector[String], metadata: Map[String, Vector[String]], stringToMaybeLiteral: String => Option[Literal]): Vector[Literal] = {
    properties.headOption.flatMap(metadata.get).map(_.flatMap(stringToMaybeLiteral)).getOrElse(Vector.empty)
  }

  private def getUTCDateTimeLiteralsFromMetadata(metadata: Map[String, Vector[String]], properties: Vector[String]): Vector[Literal] =
    properties.headOption.flatMap(metadata.get).map(rawValues => {
      rawValues.map(rawValue => {
        val utcDateTime = parseAsUTC(rawValue)
        valueFactory.createLiteral(datatypeFactory.newXMLGregorianCalendar(GregorianCalendar.from(utcDateTime.toZonedDateTime)))
      })
    }).getOrElse(Vector.empty)

  //Values with an offset (or zone) are converted to the equivalent UTC instant, values without one are assumed to be UTC.
  //Values without a time are taken as midnight UTC on the given date, ignoring any offset so that the date doesn't change.
  private def parseAsUTC(rawValue: String): OffsetDateTime =
    Try(DateTimeFormatter.ISO_DATE_TIME.parseBest(rawValue, OffsetDateTime.from, LocalDateTime.from))
      .getOrElse(LocalDate.parse(rawValue, DateTimeFormatter.ISO_DATE)) match {
      case withOffset: OffsetDateTime => withOffset.withOffsetSameInstant(ZoneOffset.UTC)
      case withoutOffset: LocalDateTime => withoutOffset.atOffset(ZoneOffset.UTC)
      case dateOnly: LocalDate => dateOnly.atStartOfDay.atOffset(ZoneOffset.UTC)
    }

  private def getGeoLiteralsFromMetadata(metadata: Map[String, Vector[String]], properties: Vector[String]): Vector[Literal] = {
    //TODO This will blow up if the user hasn't set up their mapping configuration appropriately (i.e. it doesn't have two elements in properties)
    val rawLats = metadata.getOrElse(properties(0), Vector.empty)
    val rawLongs = metadata.getOrElse(properties(1), Vector.empty)
    (rawLats zip rawLongs).map((rawLat, rawLong) => {
      valueFactory.createLiteral(gpsCoordsToWKTPoint(rawLat, rawLong), GeoCoordinatesLiteralType)
    })
  }
}
