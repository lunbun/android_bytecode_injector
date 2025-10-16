package io.github.lunbun.androidbytecodeinjector.transform

import io.github.lunbun.androidbytecodeinjector.*
import io.github.lunbun.androidbytecodeinjector.AccessWidenFieldConfig
import io.github.lunbun.androidbytecodeinjector.AccessWidenMethodConfig
import io.github.lunbun.androidbytecodeinjector.CodeConfigVisitor
import io.github.lunbun.androidbytecodeinjector.OverwriteConfig
import io.github.lunbun.androidbytecodeinjector.PrimitiveType
import org.gradle.internal.impldep.org.objectweb.asm.Opcodes
import org.objectweb.asm.MethodVisitor

internal class OverwriteMethodVisitor(
    private val access: Int,
    private val desc: String,
    private val replacement: MethodSpecifier,
    api: Int,
    private var visitor: MethodVisitor?     // Do not use built-in mv, since we want to overwrite the method entirely
) : ExposedMethodVisitor(api, null) {
    override fun setMethodVisitor(mv: MethodVisitor) {
        this.visitor = mv
    }

    override fun visitEnd() {
        visitor?.visitCode()
        visitor?.let { emitForwardCall(access, desc, replacement, false, true, it) }
        visitor?.visitEnd()
    }
}

internal class InjectAtHeadMethodVisitor(
    private val access: Int,
    private val desc: String,
    private val injection: MethodSpecifier,
    api: Int,
    mv: MethodVisitor?
) : ExposedMethodVisitor(api, mv) {
    override fun visitCode() {
        super.visitCode()
        emitForwardCall(access, desc, injection, false, false, this)
    }
}

internal class AccessWidenAccessorGeneratorMethodVisitor(
    private val access: Int,
    private val desc: String,
    private val target: MethodSpecifier,
    private val isInstance: Boolean,
    api: Int,
    private var visitor: MethodVisitor?     // Do not use built-in mv, since we want to generate a new method entirely
) : ExposedMethodVisitor(api, null) {
    override fun setMethodVisitor(mv: MethodVisitor) {
        this.visitor = mv
    }

    override fun visitEnd() {
        visitor?.visitCode()
        visitor?.let { emitForwardCall(access, desc, target, isInstance, true, it) }
        visitor?.visitEnd()
    }
}

internal class AccessWidenGetterGeneratorMethodVisitor(
    private val target: FieldSpecifier,
    private val isInstance: Boolean,
    api: Int,
    private var visitor: MethodVisitor?     // Do not use built-in mv, since we want to generate a new method entirely
) : ExposedMethodVisitor(api, null) {
    override fun setMethodVisitor(mv: MethodVisitor) {
        this.visitor = mv
    }

    override fun visitEnd() {
        val fieldType = PrimitiveType.fromDesc(target.nameAndType.desc[0])
        visitor?.visitCode()
        visitor?.let {
            val ownerPath = target.owner.replace('.', '/')
            if (isInstance) {
                it.visitVarInsn(Opcodes.ALOAD, 0)
                it.visitTypeInsn(Opcodes.CHECKCAST, ownerPath)
            }
            it.visitFieldInsn(
                if (isInstance) Opcodes.GETFIELD else Opcodes.GETSTATIC,
                ownerPath,
                target.nameAndType.name,
                target.nameAndType.desc
            )
            emitReturnPrimitiveType(fieldType, it)
        }
        visitor?.visitEnd()
    }
}

internal class AccessWidenSetterGeneratorMethodVisitor(
    private val target: FieldSpecifier,
    private val isInstance: Boolean,
    api: Int,
    private var visitor: MethodVisitor?     // Do not use built-in mv, since we want to generate a new method entirely
) : ExposedMethodVisitor(api, null) {
    override fun setMethodVisitor(mv: MethodVisitor) {
        this.visitor = mv
    }

    override fun visitEnd() {
        val fieldType = PrimitiveType.fromDesc(target.nameAndType.desc[0])
        visitor?.visitCode()
        visitor?.let {
            val ownerPath = target.owner.replace('.', '/')
            if (isInstance) {
                it.visitVarInsn(Opcodes.ALOAD, 0)
                it.visitTypeInsn(Opcodes.CHECKCAST, ownerPath)
            }
            emitLoadPrimitiveType(fieldType, if (isInstance) 1 else 0, it)
            it.visitFieldInsn(
                if (isInstance) Opcodes.PUTFIELD else Opcodes.PUTSTATIC,
                ownerPath,
                target.nameAndType.name,
                target.nameAndType.desc
            )
            it.visitInsn(Opcodes.RETURN)
        }
        visitor?.visitEnd()
    }
}

internal class MethodVisitorFactory(
    var access: Int,
    var name: String,
    var descriptor: String,
    var signature: String?,
    var exceptions: Array<out String>?,
    private val api: Int,
    var mv: ExposedMethodVisitor?
) : CodeConfigVisitor<ExposedMethodVisitor?> {
    override fun visit(overwrite: OverwriteConfig): ExposedMethodVisitor =
        OverwriteMethodVisitor(access, descriptor, overwrite.replacement, api, mv)

    override fun visit(injectAtHead: InjectAtHeadConfig): ExposedMethodVisitor =
        InjectAtHeadMethodVisitor(access, descriptor, injectAtHead.injection, api, mv)

    override fun visit(accessWidenField: AccessWidenFieldConfig): ExposedMethodVisitor {
        val getter = accessWidenField.getter?.nameAndType
        val setter = accessWidenField.setter?.nameAndType
        if (getter != null && name == getter.name && descriptor == getter.desc) {
            // Generate a getter method for the target field
            access = access and (Opcodes.ACC_NATIVE.inv() and Opcodes.ACC_ABSTRACT.inv())
            return AccessWidenGetterGeneratorMethodVisitor(accessWidenField.target, accessWidenField.isInstance, api, mv)
        } else if (setter != null && name == setter.name && descriptor == setter.desc) {
            // Generate a setter method for the target field
            access = access and (Opcodes.ACC_NATIVE.inv() and Opcodes.ACC_ABSTRACT.inv())
            return AccessWidenSetterGeneratorMethodVisitor(accessWidenField.target, accessWidenField.isInstance, api, mv)
        } else {
            throw IllegalArgumentException("Invalid access widen field configuration")
        }
    }

    override fun visit(accessWidenMethod: AccessWidenMethodConfig): ExposedMethodVisitor? {
        val target = accessWidenMethod.target.nameAndType
        val accessor = accessWidenMethod.accessor.nameAndType
        if (name == target.name && descriptor == target.desc) {
            // Widen the access of the target method
            access = (access or Opcodes.ACC_PUBLIC) and (Opcodes.ACC_PRIVATE or Opcodes.ACC_PROTECTED).inv()
            return mv
        } else if (name == accessor.name && descriptor == accessor.desc) {
            // Generate an accessor method for the target method
            access = access and (Opcodes.ACC_NATIVE.inv() and Opcodes.ACC_ABSTRACT.inv())
            return AccessWidenAccessorGeneratorMethodVisitor(access, descriptor, accessWidenMethod.target, accessWidenMethod.isInstance, api, mv)
        } else {
            throw IllegalArgumentException("Invalid access widen method configuration")
        }
    }
}
