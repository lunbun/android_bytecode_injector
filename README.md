# android_bytecode_injector
Android Gradle plugin to perform bytecode transformation at compile-time.

Plugin is originally from April 2024.

## Adding to Gradle

Clone the repository and publish it to your local Maven package repository.

Add the plugin as a dependency in buildscript (e.g. Kotlin DSL):

```kotlin
buildscript {
    repositories {
        mavenLocal()
    }
    dependencies {
        classpath("io.github.lunbun:android-bytecode-injector:1.0.0")
    }
}
```

Apply the plugin to the targeted projects.

For example, to apply the plugin to all sibling projects of the current project:

```kotlin
rootProject.childProjects.forEach { (_, childProject) ->
    childProject.apply<io.github.lunbun.androidbytecodeinjector.AndroidBytecodeInjectorPlugin>()
    val androidBytecodeInjector = childProject.extensions["androidBytecodeInjector"] as io.github.lunbun.androidbytecodeinjector.AndroidBytecodeInjectorExtension
    androidBytecodeInjector.scope = InstrumentationScope.ALL
    androidBytecodeInjector.config {
        // Config here
    }
}
```

## Usage

The plugin's API is intended to be similar to
[SpongePowered's Mixin library for Minecraft modding](https://github.com/SpongePowered/Mixin).

Add your desired bytecode injections into the plugin's config in your Gradle build script.
For example,

```kotlin
androidBytecodeInjector.config {
    // Replaces the target method
    overwrite {
        target = "com.example.Class.overwriteMe(Ljava/lang/String;)V"
        replacement = "io.github.lunbun.Injection.newOverwriteMe(Lcom/example/Class;Ljava/lang/String;)V"
    }
    
    // Changes the visibility of a field by creating a getter
    accessWidenField {
        target = "com.example.Class.privateField:Ljava/lang/String;"
        getter = "io.github.lunbun.Injection.getPrivateField(Lcom/example/Class;)Ljava/lang/String;"
        isInstance = true
    }

    // Inject a method call into the beginning of a target method
    injectAtHead {
        target = "com.example.Class.injectMe(Ljava/lang/String;)V"
        injection = "io.github.lunbun.Injection.callbackInjectMe(Lcom/example/Class;Ljava/lang/String;)V"
    }
}
```
