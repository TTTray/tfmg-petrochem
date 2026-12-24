package dev.trey.tfmgpetro.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import dev.trey.tfmgpetro.TfmgPetro;
import dev.trey.tfmgpetro.pump.BigPumpBlock;
import dev.trey.tfmgpetro.pump.BigPumpBlockEntity;
import dev.trey.tfmgpetro.pump.PumpKind;
import net.createmod.catnip.animation.AnimationTickHolder;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.client.model.data.ModelData;

import java.util.EnumMap;
import java.util.Map;

/** The turning parts of the big pump. The casing is an ordinary block model; the impeller only shows while it is open. */
final class BigPumpRenderer implements BlockEntityRenderer<BigPumpBlockEntity>, Moving.Machine<BigPumpBlockEntity> {
    static final BigPumpRenderer IT = new BigPumpRenderer();
    /** The shaft, then the impeller if it has one that can be seen. */
    static final Map<PumpKind, java.util.List<dev.engine_room.flywheel.lib.model.baked.PartialModel>> PARTS = new EnumMap<>(PumpKind.class);
    static { for (PumpKind k : PumpKind.values()) PARTS.put(k, k.bent ? java.util.List.of(Moving.part(k.id + "_shaft")) : java.util.List.of(Moving.part(k.id + "_shaft"), Moving.part(k.id + "_impeller"))); }
    static final Map<PumpKind, java.util.List<dev.engine_room.flywheel.lib.model.baked.PartialModel>> FAR = new EnumMap<>(PumpKind.class);
    static { for (PumpKind k : PumpKind.values()) FAR.put(k, k.bent ? PARTS.get(k) : java.util.List.of(PARTS.get(k).getFirst(), Moving.part(k.id + "_impeller_far"))); }

    static ModelResourceLocation model(String name) { return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(TfmgPetro.MODID, "block/" + name)); }

    @Override
    public void render(BigPumpBlockEntity pump, float partial, PoseStack pose, MultiBufferSource buffers, int light, int overlay) { Moving.draw(pump, partial, pose, buffers, this, PARTS.get(pump.kind), FAR.get(pump.kind)); }

    @Override public int light(BigPumpBlockEntity pump) { return pump.getLevel() == null ? 0xF000F0 : net.minecraft.client.renderer.LevelRenderer.getLightColor(pump.getLevel(), pump.getBlockPos()); }

    @Override
    public void place(BigPumpBlockEntity pump, float partial, PoseStack pose, Moving.Out to) {
        if (!(pump.getBlockState().getBlock() instanceof BigPumpBlock)) return;
        var facing = pump.getBlockState().getValue(BigPumpBlock.FACING);
        float angle = AnimationTickHolder.getRenderTime(pump.getLevel()) * pump.shaftSpeed() * 0.3F % 360;
        // The model's shaft runs along x; Create counts the turn about the positive axis of the world.
        boolean flipped = facing.getClockWise().getAxisDirection() == net.minecraft.core.Direction.AxisDirection.NEGATIVE;
        pose.pushPose();
        float up = 0.5F + pump.kind.shaftUp;
        pose.translate(0.5, up, 0.5);
        pose.mulPose(Axis.YP.rotationDegrees(-facing.toYRot()));
        pose.mulPose(Axis.XP.rotationDegrees(flipped ? angle : -angle));
        pose.translate(-0.5, -up, -0.5);
        to.put(0, 0xFFFFFF, pose);
        if (!pump.kind.bent && pump.getBlockState().getValue(BigPumpBlock.OPEN)) to.put(1, 0xFFFFFF, pose);
        pose.popPose();
    }

    static void draw(ModelResourceLocation id, PoseStack pose, MultiBufferSource buffers, int light, int overlay) { draw(id, -1, pose, buffers, light, overlay); }

    /** tint: colour of the parts that take dye. */
    static void draw(ModelResourceLocation id, int tint, PoseStack pose, MultiBufferSource buffers, int light, int overlay) {
        var model = Minecraft.getInstance().getModelManager().getModel(id);
        Minecraft.getInstance().getBlockRenderer().getModelRenderer().renderModel(pose.last(), buffers.getBuffer(RenderType.cutout()), null, model,
                (tint >> 16 & 255) / 255F, (tint >> 8 & 255) / 255F, (tint & 255) / 255F, light, overlay, ModelData.EMPTY, RenderType.cutout());
    }
}
