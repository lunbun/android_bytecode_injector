package io.github.lunbun.androidbytecodeinjector

import com.android.build.api.instrumentation.InstrumentationScope
import com.android.build.api.variant.VariantSelector

interface CodeConfigDSLVisitor<T> {
    fun visit(overwrite: OverwriteDSL) : T
    fun visit(injectAtHead: InjectAtHeadDSL) : T
    fun visit(accessWidenField: AccessWidenFieldDSL) : T
    fun visit(accessWidenMethod: AccessWidenMethodDSL) : T
}

interface CodeConfigDSL {
    fun <T> accept(visitor: CodeConfigDSLVisitor<T>) : T
}

data class OverwriteDSL(
    var target: String? = null,         // The target method that you wish to overwrite
    var replacement: String? = null     // The method that will be used to replace the target method
) : CodeConfigDSL {
    override fun <T> accept(visitor: CodeConfigDSLVisitor<T>): T = visitor.visit(this)
}

data class InjectAtHeadDSL(
    var target: String? = null,         // The target method that you wish to inject
    var injection: String? = null       // The method that will be injected into the target method
) : CodeConfigDSL {
    override fun <T> accept(visitor: CodeConfigDSLVisitor<T>): T = visitor.visit(this)
}

data class AccessWidenMethodDSL(
    var target: String? = null,         // The target method that you wish to access
    var accessor: String? = null,       // The method that will be used to access the target method
    var isInstance: Boolean? = null     // If the target method is an instance or static method
) : CodeConfigDSL {
    override fun <T> accept(visitor: CodeConfigDSLVisitor<T>): T = visitor.visit(this)
}

data class AccessWidenFieldDSL(
    var target: String? = null,         // The target field that you wish to access
    var getter: String? = null,         // The method that will be used to get the target field (can be null to not generate getter)
    var setter: String? = null,         // The method that will be used to set the target field (can be null to not generate setter)
    var isInstance: Boolean? = null     // If the target field is an instance or static field
) : CodeConfigDSL {
    override fun <T> accept(visitor: CodeConfigDSLVisitor<T>): T = visitor.visit(this)
}

class InjectionConfigDSL {
    internal val configs = mutableListOf<CodeConfigDSL>()

    fun overwrite(action: OverwriteDSL.() -> Unit) {
        val config = OverwriteDSL()
        config.action()
        configs.add(config)
    }

    fun injectAtHead(action: InjectAtHeadDSL.() -> Unit) {
        val config = InjectAtHeadDSL()
        config.action()
        configs.add(config)
    }

    fun accessWidenField(action: AccessWidenFieldDSL.() -> Unit) {
        val config = AccessWidenFieldDSL()
        config.action()
        configs.add(config)
    }

    fun accessWidenMethod(action: AccessWidenMethodDSL.() -> Unit) {
        val config = AccessWidenMethodDSL()
        config.action()
        configs.add(config)
    }
}

open class AndroidBytecodeInjectorExtension {
    var scope: InstrumentationScope = InstrumentationScope.ALL
    var variants: VariantSelector.() -> Unit = {}
    var config: InjectionConfigDSL = InjectionConfigDSL()

    fun config(action: InjectionConfigDSL.() -> Unit) = config.action()
}
