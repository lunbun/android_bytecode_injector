package io.github.lunbun.androidbytecodeinjector.transform

import com.android.build.api.instrumentation.AsmClassVisitorFactory
import com.android.build.api.instrumentation.ClassContext
import com.android.build.api.instrumentation.ClassData
import com.android.build.api.instrumentation.InstrumentationParameters
import io.github.lunbun.androidbytecodeinjector.ClassConfig
import io.github.lunbun.androidbytecodeinjector.InjectionConfig
import io.github.lunbun.androidbytecodeinjector.NameAndType
import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Nested
import org.objectweb.asm.ClassVisitor
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor

internal class InjectionClassVisitor(
    private val classConfig: ClassConfig, api: Int, cv: ClassVisitor?
) : ClassVisitor(api, cv) {
    override fun visitField(
        access: Int,
        name: String?,
        descriptor: String?,
        signature: String?,
        value: Any?
    ): FieldVisitor {
        if (name == null || descriptor == null) {
            return super.visitField(access, name, descriptor, signature, value)
        }

        val nameAndType = NameAndType(name, descriptor)
        val configs = classConfig[nameAndType]
            ?: return super.visitField(access, name, descriptor, signature, value)

        val factory = FieldVisitorFactory(access, name, descriptor, signature, value, api, null)
        var lastFv: ExposedFieldVisitor? = null   // The field visitor at the end of the chain
        for (config in configs) {
            println("AndroidBytecodeInjectorPlugin: Injecting field $nameAndType with $config")
            factory.fv = config.accept(factory)
            lastFv = lastFv ?: factory.fv
        }

        // Call the super's field visitor last, in case any of the factory's methods modified the field visitor
        // parameters. This is hacky, but it works.
        val superFv = super.visitField(
            factory.access, factory.name, factory.descriptor, factory.signature, factory.value
        )
        if (lastFv != null) {
            lastFv.setFieldVisitor(superFv)
            return factory.fv!!
        } else {
            return superFv
        }
    }

    override fun visitMethod(
        access: Int,
        name: String?,
        descriptor: String?,
        signature: String?,
        exceptions: Array<out String>?
    ): MethodVisitor {
        if (name == null || descriptor == null) {
            return super.visitMethod(access, name, descriptor, signature, exceptions)
        }

        val nameAndType = NameAndType(name, descriptor)
        val configs = classConfig[nameAndType]
            ?: return super.visitMethod(access, name, descriptor, signature, exceptions)

        val factory = MethodVisitorFactory(access, name, descriptor, signature, exceptions, api, null)
        var lastMv: ExposedMethodVisitor? = null   // The method visitor at the end of the chain
        for (config in configs) {
            println("AndroidBytecodeInjectorPlugin: Injecting method $nameAndType with $config")
            factory.mv = config.accept(factory)
            lastMv = lastMv ?: factory.mv
        }

        // Call the super's method visitor last, in case any of the factory's methods modified the method visitor
        // parameters. This is hacky, but it works.
        val superMv = super.visitMethod(
            factory.access, factory.name, factory.descriptor, factory.signature, factory.exceptions
        )
        if (lastMv != null) {
            lastMv.setMethodVisitor(superMv)
            return factory.mv!!
        } else {
            return superMv
        }
    }
}

internal abstract class InjectionTransformFactory : AsmClassVisitorFactory<InjectionTransformFactory.Parameters> {
    interface Parameters : InstrumentationParameters {
        @get:Nested
        var config: InjectionConfig

        @get:Input
        var invalidateCacheTime: Long
    }

    private val params: Parameters get() = parameters.get()

    override fun createClassVisitor(classContext: ClassContext, nextClassVisitor: ClassVisitor): ClassVisitor {
        println("AndroidBytecodeInjectorPlugin: Instrumenting ${classContext.currentClassData.className}")
        return InjectionClassVisitor(
            params.config.configs[classContext.currentClassData.className]!!,
            instrumentationContext.apiVersion.get(),
            nextClassVisitor
        )
    }

    override fun isInstrumentable(classData: ClassData): Boolean = params.config.shouldInstrument(classData.className)
}
