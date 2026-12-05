name := "tela"

version in Global := "0.0"

scalaVersion in Global := "3.3.9"

lazy val commonSettings = List(
  scalacOptions ++= Seq(
    "-Wvalue-discard",
    "-Xfatal-warnings"
  ),
  Test / scalacOptions --= Seq(
    "-Wvalue-discard",
  ),
  // Tika 4.2 (via tika-serialization) pulls in jackson-databind 2.22.x, but Pekko brings in the 2.21.x Jackson modules,
  // and jackson-module-scala refuses to start against a databind from a different minor version
  dependencyOverrides ++= Seq(
    "com.fasterxml.jackson.module" %% "jackson-module-scala" % "2.22.4",
    "com.fasterxml.jackson.module" % "jackson-module-parameter-names" % "2.22.4",
    "com.fasterxml.jackson.datatype" % "jackson-datatype-jsr310" % "2.22.4",
    "com.fasterxml.jackson.datatype" % "jackson-datatype-jdk8" % "2.22.4",
    "com.fasterxml.jackson.dataformat" % "jackson-dataformat-cbor" % "2.22.4"
  )
)

lazy val tela = (project in file(".")) aggregate(runner, baseinterfaces, xmpp, web, datastore)

lazy val runner = project.settings(commonSettings).dependsOn(web, xmpp, datastore).dependsOn(baseinterfaces % "test->test").enablePlugins(PlayScala)

lazy val baseinterfaces = project.settings(commonSettings)

lazy val xmpp = project.settings(commonSettings).dependsOn(baseinterfaces % "compile->compile;test->test")

lazy val web = project.settings(commonSettings).dependsOn(baseinterfaces % "compile->compile;test->test")

lazy val datastore = project.settings(commonSettings).dependsOn(baseinterfaces % "compile->compile;test->test")
