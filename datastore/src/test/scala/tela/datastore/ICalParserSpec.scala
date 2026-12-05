package tela.datastore

import org.apache.tika.io.TikaInputStream

import java.nio.file.{Files, Path}
import org.apache.tika.metadata.{Metadata, TikaCoreProperties}
import org.apache.tika.parser.ParseContext
import org.apache.tika.sax.BodyContentHandler
import org.scalatest.matchers.should.Matchers.*

class ICalParserSpec extends DataStoreBaseSpec {
  "ICalParser" should "extract title, description lat/long and date for event" in {
    val metadata = getMetadataFromIcalFile(TestIcalFileWithEvent)

    metadata.get(TikaCoreProperties.TITLE) should === ("DDD London #3 - Strategic and Collaborative Domain-Driven Design")
    metadata.get(TikaCoreProperties.DESCRIPTION) should === ("Domain-Driven Design London / DDD London\nTuesday, July 5 at 6:30 PM")
    metadata.get(TikaCoreProperties.LATITUDE) should === ("51.52")
    metadata.get(TikaCoreProperties.LONGITUDE) should === ("-0.10")
    metadata.get(TikaCoreProperties.METADATA_DATE) should === ("2016-07-05T17:30:00Z")
  }

  it should "return no metadata for a file without an event" in {
    val metadata = getMetadataFromIcalFile(TestIcalFileWithoutEvent)
    metadata.size() should === (0)
  }

  it should "return no metadata for a file with an empty event" in {
    val metadata = getMetadataFromIcalFile(TestIcalFileWithEmptyEvent)
    metadata.size() should === (0)
  }

  private def getMetadataFromIcalFile(filename: Path): Metadata = {
    val parser = new ICalParser()
    val metadata = new Metadata()
    val handler = new BodyContentHandler(-1)
    val context = new ParseContext()

    val stream = TikaInputStream.get(Files.newInputStream(filename))
    try {
      parser.parse(stream, handler, metadata, context)
      metadata
    } finally {
      stream.close()
    }
  }
}
