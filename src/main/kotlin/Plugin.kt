package io.github.lunbun.androidbytecodeinjector

import com.android.build.api.variant.AndroidComponentsExtension
import com.android.build.api.variant.Variant
import io.github.lunbun.androidbytecodeinjector.transform.InjectionTransformFactory
import org.gradle.api.Plugin
import org.gradle.api.Project

class AndroidBytecodeInjectorPlugin : Plugin<Project> {
    private lateinit var extension: AndroidBytecodeInjectorExtension
    private var config: InjectionConfig? = null

    private fun maybeParseConfig(): InjectionConfig {
        if (config == null) {
            config = InjectionConfig.fromDsl(extension.config)
        }
        return config!!
    }

    private fun registerTransform(variant: Variant) {
        variant.instrumentation.transformClassesWith(
            InjectionTransformFactory::class.java,
            extension.scope
        ) { params ->
            params.config = maybeParseConfig()
            params.invalidateCacheTime = System.currentTimeMillis()
        }
    }

    override fun apply(project: Project) {
        extension = project.extensions.create(
            "androidBytecodeInjector",
            AndroidBytecodeInjectorExtension::class.java
        )

        project.pluginManager.withPlugin("com.android.application") {
            val androidComponents = project.extensions.getByType(AndroidComponentsExtension::class.java)
            val selector = androidComponents.selector()
            extension.variants(selector)
            androidComponents.onVariants(selector) { variant ->
                registerTransform(variant)
            }
        }
    }
}
