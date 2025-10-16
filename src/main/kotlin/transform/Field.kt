package io.github.lunbun.androidbytecodeinjector.transform

import io.github.lunbun.androidbytecodeinjector.*
import io.github.lunbun.androidbytecodeinjector.AccessWidenFieldConfig
import io.github.lunbun.androidbytecodeinjector.AccessWidenMethodConfig
import io.github.lunbun.androidbytecodeinjector.CodeConfigVisitor
import io.github.lunbun.androidbytecodeinjector.InjectAtHeadConfig
import io.github.lunbun.androidbytecodeinjector.OverwriteConfig
import org.objectweb.asm.Opcodes

internal class FieldVisitorFactory(
    var access: Int,
    var name: String,
    var descriptor: String,
    var signature: String?,
    var value: Any?,
    private val api: Int,
    var fv: ExposedFieldVisitor?
)  : CodeConfigVisitor<ExposedFieldVisitor?> {
    override fun visit(overwrite: OverwriteConfig): ExposedFieldVisitor? = fv

    override fun visit(injectAtHead: InjectAtHeadConfig): ExposedFieldVisitor? = fv

    override fun visit(accessWidenField: AccessWidenFieldConfig): ExposedFieldVisitor? {
        access = (access or Opcodes.ACC_PUBLIC) and (Opcodes.ACC_PRIVATE or Opcodes.ACC_PROTECTED).inv()
        return fv
    }

    override fun visit(accessWidenMethod: AccessWidenMethodConfig): ExposedFieldVisitor? = fv
}
