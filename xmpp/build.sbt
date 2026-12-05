name := "xmpp"

libraryDependencies ++= Seq(
  "org.igniterealtime.smack" % "smack-extensions" % "4.5.0",
  "org.igniterealtime.smack" % "smack-tcp" % "4.5.0",
  "org.igniterealtime.smack" % "smack-java11" % "4.5.0", // This is needed for Java 8 or higher
  "org.scala-lang.modules" %% "scala-xml" % "2.5.0",
  "com.typesafe.scala-logging" %% "scala-logging" % "3.9.6"
)
