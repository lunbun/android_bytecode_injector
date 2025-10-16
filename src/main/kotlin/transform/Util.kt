package io.github.lunbun.androidbytecodeinjector.transform

import io.github.lunbun.androidbytecodeinjector.MethodDescriptor
import io.github.lunbun.androidbytecodeinjector.MethodSpecifier
import io.github.lunbun.androidbytecodeinjector.PrimitiveType
import org.gradle.internal.impldep.org.objectweb.asm.Opcodes
import org.objectweb.asm.FieldVisitor
import org.objectweb.asm.MethodVisitor

// Hackish solution (see InjectionClassVisitor) to allow delaying the call to the super's field/method visitor until the
// end of the chain.
internal abstract class ExposedFieldVisitor(api: Int, fv: FieldVisitor?) : FieldVisitor(api, fv) {
    open fun setFieldVisitor(fv: FieldVisitor) {
        this.fv = fv
    }
}

internal abstract class ExposedMethodVisitor(api: Int, mv: MethodVisitor?) : MethodVisitor(api, mv) {
    open fun setMethodVisitor(mv: MethodVisitor) {
        this.mv = mv
    }
}

internal fun emitLoadPrimitiveType(type: PrimitiveType, offset: Int, mv: MethodVisitor) {
    when (type) {
        PrimitiveType.BOOLEAN,
        PrimitiveType.CHAR,
        PrimitiveType.BYTE,
        PrimitiveType.SHORT,
        PrimitiveType.INT -> mv.visitVarInsn(Opcodes.ILOAD, offset)

        PrimitiveType.LONG -> mv.visitVarInsn(Opcodes.LLOAD, offset)
        PrimitiveType.FLOAT -> mv.visitVarInsn(Opcodes.FLOAD, offset)
        PrimitiveType.DOUBLE -> mv.visitVarInsn(Opcodes.DLOAD, offset)
        PrimitiveType.OBJECT -> mv.visitVarInsn(Opcodes.ALOAD, offset)
        PrimitiveType.VOID -> throw IllegalArgumentException("Cannot have void parameter")
    }
}

internal fun emitReturnPrimitiveType(type: PrimitiveType, mv: MethodVisitor) {
    when (type) {
        PrimitiveType.BOOLEAN,
        PrimitiveType.CHAR,
        PrimitiveType.BYTE,
        PrimitiveType.SHORT,
        PrimitiveType.INT -> mv.visitInsn(Opcodes.IRETURN)

        PrimitiveType.LONG -> mv.visitInsn(Opcodes.LRETURN)
        PrimitiveType.FLOAT -> mv.visitInsn(Opcodes.FRETURN)
        PrimitiveType.DOUBLE -> mv.visitInsn(Opcodes.DRETURN)
        PrimitiveType.OBJECT -> mv.visitInsn(Opcodes.ARETURN)
        PrimitiveType.VOID -> mv.visitInsn(Opcodes.RETURN)
    }
}

// Emits bytecode to forward the call from the caller to the callee.
// If the return value is not forwarded, it will be popped off the stack.
internal fun emitForwardCall(
    callerAccess: Int,
    callerRawDesc: String,
    callee: MethodSpecifier,
    calleeIsInstance: Boolean,
    shouldReturn: Boolean,
    mv: MethodVisitor
) {
    val callerIsStatic = callerAccess and Opcodes.ACC_STATIC != 0
    val callerDesc = MethodDescriptor.from(callerRawDesc)

    val calleeEffectiveParams = MethodDescriptor.from(callee.nameAndType.desc).parameters.toMutableList()
    if (calleeIsInstance) {
        // If the callee is an instance method, it effectively has an additional parameter for the this. instance
        calleeEffectiveParams.add(0, PrimitiveType.OBJECT)
    }

    // Load parameters onto stack
    var offset = 0
    var index = 0
    fun addParam(param: PrimitiveType) {
        if (index >= calleeEffectiveParams.size) {
            throw IllegalArgumentException("Forwarded method parameter count mismatch, expected ${calleeEffectiveParams.size} but exceeded")
        }
        if (param != calleeEffectiveParams[index]) {
            throw IllegalArgumentException("Forwarded callee method has incorrect parameter type at index $index, expected $param but got ${calleeEffectiveParams[index]}")
        }

        emitLoadPrimitiveType(param, offset, mv)
        offset += if (param == PrimitiveType.LONG || param == PrimitiveType.DOUBLE) 2 else 1
        index++
    }

    if (!callerIsStatic) {
        addParam(PrimitiveType.OBJECT)
    }
    for (param in callerDesc.parameters) {
        addParam(param)
    }

    // Call replacement method
    mv.visitMethodInsn(
        if (calleeIsInstance) Opcodes.INVOKEVIRTUAL else Opcodes.INVOKESTATIC,
        callee.owner.replace('.', '/'),
        callee.nameAndType.name,
        callee.nameAndType.desc,
        calleeIsInstance
    )

    if (shouldReturn) {
        emitReturnPrimitiveType(callerDesc.returnType, mv)
    } else {
        // Pop off the return value if it's not needed
        when (callerDesc.returnType) {
            PrimitiveType.BOOLEAN,
            PrimitiveType.CHAR,
            PrimitiveType.BYTE,
            PrimitiveType.SHORT,
            PrimitiveType.INT,
            PrimitiveType.OBJECT -> mv.visitInsn(Opcodes.POP)

            PrimitiveType.LONG -> mv.visitInsn(Opcodes.POP2)
            PrimitiveType.FLOAT,
            PrimitiveType.DOUBLE,
            PrimitiveType.VOID -> Unit
        }
    }
}
