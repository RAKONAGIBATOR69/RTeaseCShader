package com.rteasecshader.mod.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Minimal ASM 5 transformer hooking RenderGlobal.renderBlockLayer (func_174977_a)
 * to bind/unbind per-layer GLSL programs (terrain, foliage wind, water) cleanly.
 */
public final class RenderLayerTransformer implements IClassTransformer {

    private static final String TARGET_CLASS = "net.minecraft.client.renderer.RenderGlobal";
    private static final String HOOK_OWNER = "com/rteasecshader/mod/asm/RenderLayerHooks";
    private static final String LAYER_DESC = "(Lnet/minecraft/util/EnumWorldBlockLayer;)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null || !TARGET_CLASS.equals(transformedName)) {
            return basicClass;
        }

        ClassNode classNode = new ClassNode();
        ClassReader reader = new ClassReader(basicClass);
        reader.accept(classNode, 0);

        boolean patched = false;
        for (MethodNode method : classNode.methods) {
            if (("renderBlockLayer".equals(method.name) || "func_174977_a".equals(method.name))
                    && method.desc.startsWith("(Lnet/minecraft/util/EnumWorldBlockLayer;")) {
                patchRenderBlockLayer(method);
                patched = true;
                break;
            }
        }

        if (!patched) {
            return basicClass;
        }

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        classNode.accept(writer);
        return writer.toByteArray();
    }

    private static void patchRenderBlockLayer(MethodNode method) {
        // Inject preBlockLayer(blockLayerIn) at method entry (local var 1 is EnumWorldBlockLayer)
        InsnList pre = new InsnList();
        pre.add(new VarInsnNode(Opcodes.ALOAD, 1));
        pre.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK_OWNER, "preBlockLayer", LAYER_DESC, false));
        method.instructions.insert(pre);

        // Inject postBlockLayer(blockLayerIn) before every IRETURN instruction
        AbstractInsnNode[] nodes = method.instructions.toArray();
        for (AbstractInsnNode insn : nodes) {
            if (insn.getOpcode() == Opcodes.IRETURN) {
                InsnList post = new InsnList();
                post.add(new VarInsnNode(Opcodes.ALOAD, 1));
                post.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK_OWNER, "postBlockLayer", LAYER_DESC, false));
                method.instructions.insertBefore(insn, post);
            }
        }
    }
}
