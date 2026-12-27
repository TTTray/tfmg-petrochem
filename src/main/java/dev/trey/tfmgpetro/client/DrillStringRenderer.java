package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import com.simibubi.create.content.contraptions.behaviour.MovementContext;
import com.simibubi.create.content.contraptions.render.ContraptionMatrices;
import dev.trey.tfmgpetro.well.DrillStringBlock;
import dev.trey.tfmgpetro.well.RotaryTableBlock;
import dev.trey.tfmgpetro.well.RotaryTableBlockEntity;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;

/** The ring of the Rotary Table, and the string while something pushes it: head and stems turn as fast as the table does. */
public final class DrillStringRenderer implements BlockEntityRenderer<RotaryTableBlockEntity> {
    static final ModelResourceLocation RING = BigPumpRenderer.model("rotary_ring"), STEM = BigPumpRenderer.model("drill_stem"), COLLAR = BigPumpRenderer.model("drill_collar");

    private static float angle(Level l, RotaryTableBlockEntity t) { return t == null || !t.on() ? 0 : AnimationTickHolder.getRenderTime(l) * t.getSpeed() * 0.15F % 360; }

    private static void turn(PoseStack pose, float angle) {
        pose.translate(0.5, 0, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(angle));
        pose.translate(-0.5, 0, -0.5);
    }

    @Override
    public void render(RotaryTableBlockEntity t, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        Direction front = t.getBlockState().getValue(RotaryTableBlock.HORIZONTAL_FACING);
        RigRenderer.shaft(t, front.getOpposite(), pose, buffers, light);
        pose.pushPose();
        pose.translate(front.getStepX(), 0, front.getStepZ());
        turn(pose, angle(t.getLevel(), t));
        BigPumpRenderer.draw(RING, pose, buffers, t.getLevel() == null ? light : LevelRenderer.getLightColor(t.getLevel(), t.getBlockPos().relative(front)), overlay);
        pose.popPose();
    }

    public static void render(MovementContext c, ContraptionMatrices m, MultiBufferSource buffers) {
        if (c.position == null || !c.contraption.getBlocks().containsKey(c.localPos) || !c.contraption.getBlocks().get(c.localPos).state().getValue(DrillStringBlock.TURNING)) return;
        float angle = angle(c.world, dev.trey.tfmgpetro.well.Wells.table(c));
        PoseStack pose = new PoseStack();
        ContraptionMatrices.transform(pose, m.getViewProjection());
        ContraptionMatrices.transform(pose, m.getModel());
        BlockPos at = BlockPos.containing(c.position);
        turn(pose, angle);
        pose.pushPose();
        pose.translate(0.5, 0.5, 0.5);
        pose.mulPose(Axis.XP.rotationDegrees(90));
        pose.translate(-0.5, -0.5, -0.5);
        for (var part : new ModelResourceLocation[] {RigRenderer.TIP, COLLAR}) BigPumpRenderer.draw(part, pose, buffers, LevelRenderer.getLightColor(c.world, at.above()), OverlayTexture.NO_OVERLAY);
        pose.popPose();
        for (int i = 1; c.contraption.getBlocks().get(c.localPos.above(i)) instanceof StructureTemplate.StructureBlockInfo b && b.state().getBlock() instanceof DrillStringBlock; i++) {
            pose.translate(0, 1, 0);
            BigPumpRenderer.draw(STEM, pose, buffers, LevelRenderer.getLightColor(c.world, at.above(i)), OverlayTexture.NO_OVERLAY);
        }
    }
}
