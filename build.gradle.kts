val kafkaComposeFile = layout.projectDirectory.file("docker-compose.kafka.yaml")

fun registerKafkaComposeTask(taskName: String, vararg composeArguments: String) =
	tasks.register<Exec>(taskName) {
		group = "infrastructure"
		description = when (taskName) {
			"kafkaUp" -> "Start the local Kafka broker."
			"kafkaDown" -> "Stop the local Kafka broker."
			else -> "Show the local Kafka broker status."
		}
		workingDir = rootDir
		commandLine(listOf("docker", "compose", "-f", kafkaComposeFile.asFile.absolutePath) + composeArguments)
	}

registerKafkaComposeTask("kafkaUp", "up", "-d")
registerKafkaComposeTask("kafkaDown", "down")
registerKafkaComposeTask("kafkaStatus", "ps")
