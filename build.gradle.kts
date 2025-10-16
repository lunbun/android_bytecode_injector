plugins {
    kotlin("jvm") version "1.8.22"
    id("java-library")
    id("java-gradle-plugin")
    id("com.gradle.plugin-publish") version "1.2.1"
}

group = "io.github.lunbun"
version = "1.0.0"

repositories {
    mavenCentral()
    google()
}

dependencies {
    implementation("com.android.tools.build:gradle:7.2.0")
}

kotlin {
    jvmToolchain(8)
}

gradlePlugin {
    plugins {
        create("android-bytecode-injector") {
            id = "io.github.lunbun.android-bytecode-injector"
            implementationClass = "io.github.lunbun.androidbytecodeinjector.AndroidBytecodeInjectorPlugin"
        }
    }
}

publishing {
    repositories {
        mavenLocal()
    }
}
