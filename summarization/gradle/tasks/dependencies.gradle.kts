import java.util.Properties

val postgresCredentialsFile = layout.buildDirectory.file("credentials/credentials.properties")

val postgresVersion = 18
val dbName = "summarization_service_db"

tasks.register<Exec>("runPostgres") {
    group = "deploy"
    dependsOn("generateServiceCredentials")
    description = "Run local PostgreSQL"

    val credentialsFileProvider = postgresCredentialsFile
    val pgVersion = postgresVersion

    inputs.file(credentialsFileProvider)

    doFirst {
        val values = Properties().apply {
            credentialsFileProvider.get().asFile.inputStream().use(::load)
        }

        commandLine(
            "docker", "run", "--detach", "--name", dbName,
            "--publish", "5433:5432",
            "--env", "POSTGRES_DB=$dbName",
            "--env", "POSTGRES_USER=${values.getProperty("username")}",
            "--env", "POSTGRES_PASSWORD=${values.getProperty("password")}",
            "postgres:$pgVersion"
        )
    }
}