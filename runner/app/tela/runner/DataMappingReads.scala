package tela.runner

import play.api.libs.functional.syntax.*
import play.api.libs.json.*
import tela.baseinterfaces.*
import tela.baseinterfaces.MultiplicityStrategy.Aggregate

import java.net.URI

object DataMappingReads {
  implicit val simpleObjectReads: Reads[SimpleObject] = (
    (JsPath \ "properties").read[Vector[String]] and
      (JsPath \ "dataType").read[String].map(DataType.valueOf) and
      (JsPath \ "multiplicityStrategy").readNullable[String].map(multiplicityStrategy =>
        multiplicityStrategy.map(MultiplicityStrategy.valueOf).getOrElse(Aggregate))
    ) (SimpleObject.apply _)

  implicit lazy val complexObjectReads: Reads[ComplexObject] = (
    (JsPath \ DataStoreConnection.ObjectTypeKey).read[String].map(new URI(_)) and
      (JsPath \ "children").lazyRead[Vector[(URI, RDFObjectDefinition)]](childrenReads)
    ) (ComplexObject.apply _)

  //Preserves the order of the children as they appear in the JSON
  private def childrenReads: Reads[Vector[(URI, RDFObjectDefinition)]] = (json: JsValue) =>
    json.validate[JsObject].flatMap(_.fields.foldLeft[JsResult[Vector[(URI, RDFObjectDefinition)]]](JsSuccess(Vector.empty)) {
      case (children, (key, value)) =>
        children.flatMap(acc => value.validate(definitionsReads).repath(JsPath \ key).map(definitions => acc ++ definitions.map(new URI(key) -> _)))
    })

  //A child is either a single definition, or a non-empty array of definitions for the same key
  private def definitionsReads: Reads[Vector[RDFObjectDefinition]] = Reads {
    case array: JsArray => array.validate(Reads.minLength[Vector[RDFObjectDefinition]](1))
    case other => other.validate[RDFObjectDefinition].map(Vector(_))
  }

  implicit val rdfObjectDefinitionReads: Reads[RDFObjectDefinition] = (json: JsValue) => {
    json.validate[SimpleObject].orElse(Json.fromJson[ComplexObject](json))
  }
}
