import org.gradle.jvm.tasks.Jar

plugins {
    id("com.gradleup.shadow")
    id("xyz.jpenilla.run-paper") version "3.1.0"
}

val platformPaths = setOf(
    ":spigot", "spigot:folia",
    "spigot:hook:nexo", "spigot:hook:oraxen", "spigot:hook:customheads",
    "spigot:hook:cmi", "spigot:hook:fancyholograms", "spigot:hook:decentholograms",
    "spigot:hook:holographicdisplays", "spigot:hook:itemsadder", "spigot:hook:headdatabase",
    "spigot:hook:papermc"
)
val loadedProjects: List<Project> = platformPaths.map { rootProject.project(it) }

tasks.jar {
    enabled = false
}

tasks {
    shadowJar {
        archiveFileName.set("DonateCase-${project.version}.jar")
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE

        fun registerProject(project: Project, jarTask: AbstractArchiveTask) {
            dependsOn(jarTask)
            dependsOn(project.tasks.withType<Jar>())
            from(zipTree(jarTask.archiveFile))
        }

        loadedProjects.forEach { p ->
            val task = p.tasks.findByName("shadowJar") as? AbstractArchiveTask
                ?: p.tasks.getByName("jar") as AbstractArchiveTask

            registerProject(p, task)
        }
    }
    build.get().dependsOn(shadowJar)
}

tasks.runServer {
    version("26.3")
    javaLauncher = javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(25))
    }
}