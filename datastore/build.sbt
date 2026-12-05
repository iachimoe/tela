name := "datastore"

// Since moving from the memory to the nativerdf store, the tests got a bit flaky
// and forcing non-parallel execution seems to improve this (though I thought they were non-parallel by default)
Test / parallelExecution := false

libraryDependencies ++= Seq(
  "org.eclipse.rdf4j" % "rdf4j-sail-nativerdf" % "6.1.0",
  "org.eclipse.rdf4j" % "rdf4j-sail-lucene" % "6.1.0",
  "org.eclipse.rdf4j" % "rdf4j-rio-jsonld" % "6.1.0",
  "org.eclipse.rdf4j" % "rdf4j-rio-rdfxml" % "6.1.0",

  "org.apache.tika" % "tika-serialization" % "4.2.0",
  "org.apache.tika" % "tika-core" % "4.2.0",
  "org.apache.tika" % "tika-parsers-standard-package" % "4.2.0",

  "org.mnode.ical4j" % "ical4j" % "4.5.0",
  "com.typesafe.scala-logging" %% "scala-logging" % "3.9.6"
)
