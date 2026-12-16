package com.rteasecshader.mod.asm;

import net.minecraft.launchwrapper.IClassTransformer;
import org.objectweb.asm.ClassReader;
import org.objectweb.asm.ClassWriter;
import org.objectweb.asm.Opcodes;
import org.objectweb.asm.tree.AbstractInsnNode;
import org.objectweb.asm.tree.ClassNode;
import org.objectweb.asm.tree.InsnList;
import org.objectweb.asm.tree.MethodInsnNode;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.objectweb.asm.tree.MethodNode;
import org.objectweb.asm.tree.VarInsnNode;

/**
 * Minimal ASM 5 transformer hooking RenderGlobal.renderBlockLayer (func_174977_a)
 * to bind/unbind per-layer GLSL programs (terrain, foliage wind, water) cleanly.
 */
public final class RenderLayerTransformer implements IClassTransformer {

    private static final Logger LOGGER = LogManager.getLogger("RTeaseCShaderASM");
    private static final String TARGET_RENDER_GLOBAL = "net.minecraft.client.renderer.RenderGlobal";
    private static final String TARGET_BLOCK_DISPATCHER = "net.minecraft.client.renderer.BlockRendererDispatcher";
    private static final String HOOK_OWNER = "com/rteasecshader/mod/asm/RenderLayerHooks";
    private static final String LAYER_DESC = "(Lnet/minecraft/util/EnumWorldBlockLayer;)V";
    private static final String RENDER_BLOCK_DESC =
            "(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/BlockPos;Lnet/minecraft/world/IBlockAccess;Lnet/minecraft/client/renderer/WorldRenderer;)Z";
    private static final String BEGIN_MESH_DESC = "(Lnet/minecraft/client/renderer/WorldRenderer;)V";
    private static final String END_MESH_DESC =
            "(Lnet/minecraft/block/state/IBlockState;Lnet/minecraft/util/BlockPos;Lnet/minecraft/client/renderer/WorldRenderer;)V";

    @Override
    public byte[] transform(String name, String transformedName, byte[] basicClass) {
        if (basicClass == null) {
            return null;
        }
        if (TARGET_RENDER_GLOBAL.equals(transformedName)) {
            return transformRenderGlobal(basicClass);
        }
        if (TARGET_BLOCK_DISPATCHER.equals(transformedName)) {
            return transformBlockDispatcher(basicClass);
        }
        return basicClass;
    }

    private static byte[] transformRenderGlobal(byte[] basicClass) {
        ClassNode classNode = new ClassNode();
        ClassReader reader = new ClassReader(basicClass);
        reader.accept(classNode, 0);

        boolean patched = false;
        for (MethodNode method : classNode.methods) {
            if (("renderBlockLayer".equals(method.name) || "func_174977_a".equals(method.name))
                    && method.desc.startsWith("(Lnet/minecraft/util/EnumWorldBlockLayer;")) {
                patchRenderBlockLayer(method);
                patched = true;
                LOGGER.info("Hooked RenderGlobal.{} for block layer shaders.", method.name);
                break;
            }
        }

        if (!patched) {
            LOGGER.warn("Failed to locate RenderGlobal.renderBlockLayer / func_174977_a; block layer shaders inactive.");
            return basicClass;
        }

        ClassWriter writer = new ClassWriter(ClassWriter.COMPUTE_MAXS);
        classNode.accept(writer);
        return writer.toByteArray();
    }

    private static byte[] transformBlockDispatcher(byte[] basicClass) {
        ClassNode classNode = new ClassNode();
        ClassReader reader = new ClassReader(basicClass);
        reader.accept(classNode, 0);

        boolean patched = false;
        for (MethodNode method : classNode.methods) {
            if (("renderBlock".equals(method.name) || "func_175018_a".equals(method.name))
                    && RENDER_BLOCK_DESC.equals(method.desc)) {
                patchRenderBlock(method);
                patched = true;
                LOGGER.info("Hooked BlockRendererDispatcher.{} for foliage & leaf vertex tagging.", method.name);
                break;
            }
        }

        if (!patched) {
            LOGGER.warn("Failed to locate BlockRendererDispatcher.renderBlock / func_175018_a; leaf/foliage tags disabled.");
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

    private static void patchRenderBlock(MethodNode method) {
        // Inject beginBlockMesh(worldRendererIn) at entry using thread-local tracking (preserves stack map frames)
        InsnList pre = new InsnList();
        pre.add(new VarInsnNode(Opcodes.ALOAD, 4));
        pre.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK_OWNER, "beginBlockMesh", BEGIN_MESH_DESC, false));
        method.instructions.insert(pre);

        // Inject endBlockMesh(state, pos, worldRendererIn) before every IRETURN (leaving bool return on stack)
        AbstractInsnNode[] nodes = method.instructions.toArray();
        for (AbstractInsnNode insn : nodes) {
            if (insn.getOpcode() == Opcodes.IRETURN) {
                InsnList post = new InsnList();
                post.add(new VarInsnNode(Opcodes.ALOAD, 1));
                post.add(new VarInsnNode(Opcodes.ALOAD, 2));
                post.add(new VarInsnNode(Opcodes.ALOAD, 4));
                post.add(new MethodInsnNode(Opcodes.INVOKESTATIC, HOOK_OWNER, "endBlockMesh", END_MESH_DESC, false));
                method.instructions.insertBefore(insn, post);
            }
        }
    }
}
