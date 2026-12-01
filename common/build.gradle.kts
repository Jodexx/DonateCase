plugins {
    `java-library`
}

group = "com.jodexindustries.donatecase"

repositories {
    mavenCentral()
}

dependencies {
    compileOnlyApi("com.google.code.gson:gson:2.13.2")
    compileOnlyApi("net.luckperms:api:5.5")
    compileOnlyApi(project(":api"))
    compileOnlyApi("com.github.retrooper:packetevents-api:2.13.0")
    compileOnlyApi("net.kyori:adventure-api:4.26.1")
}
dependencies {
    testImplementation(project(":api"))
    testImplementation("org.spongepowered:configurate-yaml:4.2.0")
    testImplementation("net.kyori:event-method:3.0.0")
    testImplementation(platform("org.junit:junit-bom:5.11.0"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testImplementation("org.mockito:mockito-core:5.14.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

configurations.testCompileClasspath {
    attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 21)
}

configurations.testRuntimeClasspath {
    attributes.attribute(TargetJvmVersion.TARGET_JVM_VERSION_ATTRIBUTE, 21)
}

tasks.compileTestJava {
    javaCompiler.set(javaToolchains.compilerFor {
        languageVersion.set(JavaLanguageVersion.of(21))
    })
}

tasks.test {
    javaLauncher.set(javaToolchains.launcherFor {
        languageVersion.set(JavaLanguageVersion.of(21))
    })
    useJUnitPlatform()
}
