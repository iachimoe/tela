package tela.runner

import org.scalatest.matchers.should.Matchers.*
import play.api.libs.json.{JsError, JsPath, Json, JsonValidationError}
import tela.baseinterfaces.MultiplicityStrategy.Split
import tela.baseinterfaces.{BaseSpec, ComplexObject, DataStoreConnection, SimpleObject}
import tela.runner.DataMappingReads.*

import java.net.URI

class DataMappingReadsSpec extends BaseSpec {
  "DataMappingReads" should "deserialize JSON into a ComplexObject" in {
    val expected = ComplexObject(new URI("http://schema.org/AudioObject"), Vector(
      new URI("http://schema.org/genre") -> SimpleObject(Vector("xmpDM:genre")),
      new URI("http://schema.org/name") -> SimpleObject(Vector("other:title")),
      new URI("http://schema.org/name") -> SimpleObject(Vector("dc:title")),
      new URI("http://schema.org/author") -> ComplexObject(new URI("http://schema.org/Person"),
        Vector(new URI("http://schema.org/name") -> SimpleObject(Vector("xmpDM:artist"), multiplicityStrategy = Split)))))

    val song = Json.obj(DataStoreConnection.ObjectTypeKey -> "http://schema.org/AudioObject",
      "children" -> Json.obj("http://schema.org/genre" -> Json.obj("properties" -> Json.arr("xmpDM:genre"), "dataType" -> "Text"),
        "http://schema.org/name" -> Json.arr(
          Json.obj("properties" -> Json.arr("other:title"), "dataType" -> "Text"),
          Json.obj("properties" -> Json.arr("dc:title"), "dataType" -> "Text")),
        "http://schema.org/author" -> Json.obj(DataStoreConnection.ObjectTypeKey -> "http://schema.org/Person",
          "children" -> Json.obj("http://schema.org/name" ->
            Json.obj("properties" -> Json.arr("xmpDM:artist"), "dataType" -> "Text", "multiplicityStrategy" -> "Split")))))

    song.as[ComplexObject] should === (expected)
  }

  it should "reject an empty array of definitions" in {
    val song = Json.obj(DataStoreConnection.ObjectTypeKey -> "http://schema.org/AudioObject",
      "children" -> Json.obj("http://schema.org/name" -> Json.arr()))

    song.validate[ComplexObject] should === (JsError(JsPath \ "children" \ "http://schema.org/name", JsonValidationError("error.minLength", 1)))
  }
}
