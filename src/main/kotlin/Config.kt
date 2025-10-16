package io.github.lunbun.androidbytecodeinjector

import org.gradle.api.tasks.Input
import org.gradle.api.tasks.Nested
import org.gradle.api.tasks.Optional
import java.io.Serializable

internal enum class PrimitiveType {
    BOOLEAN,
    CHAR,
    BYTE,
    SHORT,
    INT,
    LONG,
    FLOAT,
    DOUBLE,
    VOID,
    OBJECT;

    companion object {
        fun fromDesc(desc: Char): PrimitiveType {
            return when (desc) {
                'Z' -> BOOLEAN
                'C' -> CHAR
                'B' -> BYTE
                'S' -> SHORT
                'I' -> INT
                'J' -> LONG
                'F' -> FLOAT
                'D' -> DOUBLE
                'V' -> VOID
                'L' -> OBJECT
                else -> throw IllegalArgumentException("Invalid character in method descriptor")
            }
        }
    }
}

internal data class MethodDescriptor(val parameters: List<PrimitiveType>, val returnType: PrimitiveType) {
    companion object {
        fun from(desc: String): MethodDescriptor {
            var index = 0
            fun nextPrimitiveType(): PrimitiveType {
                val c = desc[index++]
                val type = PrimitiveType.fromDesc(c)
                if (type == PrimitiveType.OBJECT) {
                    val endIndex = desc.indexOf(';', index)
                    if (endIndex == -1) {
                        throw IllegalArgumentException("Method descriptor must end with ';'")
                    }
                    index = endIndex + 1
                }
                return type
            }

            if (desc[index++] != '(') {
                throw IllegalArgumentException("Method descriptor must start with '('")
            }

            val parameters = mutableListOf<PrimitiveType>()
            while (desc[index] != ')') {
                parameters.add(nextPrimitiveType())
            }

            index++
            val returnType = nextPrimitiveType()
            return MethodDescriptor(parameters, returnType)
        }
    }
}

internal data class NameAndType(
    @get:Input val name: String,
    @get:Input val desc: String
) : Serializable {
    companion object {
        fun fromMethodFqn(fqn: String): NameAndType {
            val parenthesisIndex = fqn.indexOf('(')
            if (parenthesisIndex == -1) {
                throw IllegalArgumentException("Method name and type must be in the format of <name><desc>")
            }
            val name = fqn.substring(0, parenthesisIndex)
            val desc = fqn.substring(parenthesisIndex)

            return NameAndType(name, desc)
        }

        fun fromFieldFqn(fqn: String): NameAndType {
            val colonIndex = fqn.indexOf(':')
            if (colonIndex == -1) {
                throw IllegalArgumentException("Field name and type must be in the format of <name>:<desc>")
            }
            val name = fqn.substring(0, colonIndex)
            val desc = fqn.substring(colonIndex + 1)

            return NameAndType(name, desc)
        }
    }
}

// Method or field specifier
internal data class MemberSpecifier(
    @get:Input val owner: String,
    @get:Input val nameAndType: NameAndType
) : Serializable {
    companion object {
        fun fromMethodFqn(fqn: String): MemberSpecifier {
            val dotIndex = fqn.lastIndexOf('.')
            if (dotIndex == -1) {
                throw IllegalArgumentException("Method FQN must be in the format of <owner>.<name><desc>")
            }
            val owner = fqn.substring(0, dotIndex)

            val nameAndType = NameAndType.fromMethodFqn(fqn.substring(dotIndex + 1))
            return MemberSpecifier(owner, nameAndType)
        }

        fun fromFieldFqn(fqn: String): MemberSpecifier {
            val dotIndex = fqn.lastIndexOf('.')
            if (dotIndex == -1) {
                throw IllegalArgumentException("Field FQN must be in the format of <owner>.<name>:<desc>")
            }
            val owner = fqn.substring(0, dotIndex)

            val nameAndType = NameAndType.fromFieldFqn(fqn.substring(dotIndex + 1))
            return MemberSpecifier(owner, nameAndType)
        }
    }
}

internal typealias FieldSpecifier = MemberSpecifier
internal typealias MethodSpecifier = MemberSpecifier

internal interface CodeConfigVisitor<T> {
    fun visit(overwrite: OverwriteConfig): T
    fun visit(injectAtHead: InjectAtHeadConfig): T
    fun visit(accessWidenField: AccessWidenFieldConfig): T
    fun visit(accessWidenMethod: AccessWidenMethodConfig): T
}

internal interface CodeConfig : Serializable {
    // All fields/methods that must be bytecode transformed for this config
    fun allTargets(): List<MemberSpecifier>

    fun <T> accept(visitor: CodeConfigVisitor<T>): T
}

internal data class OverwriteConfig(
    @get:Nested val target: MethodSpecifier,
    @get:Nested val replacement: MethodSpecifier
) : CodeConfig, Serializable {
    override fun allTargets(): List<MemberSpecifier> = listOf(target)

    override fun <T> accept(visitor: CodeConfigVisitor<T>): T = visitor.visit(this)
}

internal data class InjectAtHeadConfig(
    @get:Nested val target: MethodSpecifier,
    @get:Nested val injection: MethodSpecifier
) : CodeConfig, Serializable {
    override fun allTargets(): List<MemberSpecifier> = listOf(target)

    override fun <T> accept(visitor: CodeConfigVisitor<T>): T = visitor.visit(this)
}

internal data class AccessWidenMethodConfig(
    @get:Nested val target: MethodSpecifier,
    @get:Nested val accessor: MethodSpecifier,
    @get:Input val isInstance: Boolean
) : CodeConfig, Serializable {
    override fun allTargets(): List<MemberSpecifier> = listOf(target, accessor)

    override fun <T> accept(visitor: CodeConfigVisitor<T>): T = visitor.visit(this)
}

internal data class AccessWidenFieldConfig(
    @get:Nested val target: FieldSpecifier,
    @get:Nested @get:Optional val getter: MethodSpecifier?,
    @get:Nested @get:Optional val setter: MethodSpecifier?,
    @get:Input val isInstance: Boolean
) : CodeConfig, Serializable {
    override fun allTargets(): List<MemberSpecifier> {
        val targets = mutableListOf(target)
        if (getter != null) targets.add(getter)
        if (setter != null) targets.add(setter)
        return targets
    }

    override fun <T> accept(visitor: CodeConfigVisitor<T>): T = visitor.visit(this)
}

internal class CodeConfigDSLParser : CodeConfigDSLVisitor<CodeConfig> {
    override fun visit(overwrite: OverwriteDSL): CodeConfig {
        if (overwrite.target == null) throw IllegalArgumentException("Overwrite target unspecified")
        if (overwrite.replacement == null) throw IllegalArgumentException("Overwrite replacement unspecified")
        return OverwriteConfig(
            MethodSpecifier.fromMethodFqn(overwrite.target!!),
            MethodSpecifier.fromMethodFqn(overwrite.replacement!!)
        )
    }

    override fun visit(injectAtHead: InjectAtHeadDSL): CodeConfig {
        if (injectAtHead.target == null) throw IllegalArgumentException("Inject at head target unspecified")
        if (injectAtHead.injection == null) throw IllegalArgumentException("Inject at head injection unspecified")
        return InjectAtHeadConfig(
            MethodSpecifier.fromMethodFqn(injectAtHead.target!!),
            MethodSpecifier.fromMethodFqn(injectAtHead.injection!!)
        )
    }

    override fun visit(accessWidenMethod: AccessWidenMethodDSL): CodeConfig {
        if (accessWidenMethod.target == null) throw IllegalArgumentException("Access widen target unspecified")
        if (accessWidenMethod.accessor == null) throw IllegalArgumentException("Access widen accessor unspecified")
        if (accessWidenMethod.isInstance == null) throw IllegalArgumentException("Access widen isInstance unspecified")
        return AccessWidenMethodConfig(
            MethodSpecifier.fromMethodFqn(accessWidenMethod.target!!),
            MethodSpecifier.fromMethodFqn(accessWidenMethod.accessor!!),
            accessWidenMethod.isInstance!!
        )
    }

    override fun visit(accessWidenField: AccessWidenFieldDSL): CodeConfig {
        if (accessWidenField.target == null) throw IllegalArgumentException("Access widen target unspecified")
        if (accessWidenField.isInstance == null) throw IllegalArgumentException("Access widen isInstance unspecified")
        return AccessWidenFieldConfig(
            FieldSpecifier.fromFieldFqn(accessWidenField.target!!),
            accessWidenField.getter?.let { MethodSpecifier.fromMethodFqn(it) },
            accessWidenField.setter?.let { MethodSpecifier.fromMethodFqn(it) },
            accessWidenField.isInstance!!
        )
    }
}

internal typealias MethodConfig = MutableList<CodeConfig>
internal typealias ClassConfig = MutableMap<NameAndType, MethodConfig>

internal data class InjectionConfig(
    @get:Nested val configs: Map<String, ClassConfig>
) : Serializable {
    companion object {
        fun fromDsl(dsl: InjectionConfigDSL): InjectionConfig {
            val configs = mutableMapOf<String, ClassConfig>()

            val parser = CodeConfigDSLParser()
            for (config in dsl.configs) {
                val codeConfig = config.accept(parser)
                for (target in codeConfig.allTargets()) {
                    val classConfig = configs.getOrPut(target.owner) { mutableMapOf() }
                    val methodConfig = classConfig.getOrPut(target.nameAndType) { mutableListOf() }
                    methodConfig.add(codeConfig)
                }
            }

            return InjectionConfig(configs)
        }
    }

    fun shouldInstrument(className: String) = configs.containsKey(className)
}
