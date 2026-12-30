package dev.trey.tfmgpetro.dcs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ItemStack;
import dev.trey.tfmgpetro.TfmgPetro;

/** Builder only. The saved computer, displays, links and rules work in the release mod. */
public final class DemoRoom {
    public static void build(ServerLevel level) {
        BlockPos c = new BlockPos(274,-60,-16);
        var computer = Dcs.COMPUTER.get();
        level.setBlock(c, computer.defaultBlockState().setValue(ComputerBlock.FACING,Direction.SOUTH),3);
        computer.setPlacedBy(level,c,level.getBlockState(c),null,ItemStack.EMPTY);
        Dcs all = Dcs.of(level.getServer());
        Plant p = all.plant(((ScreenBlockEntity) level.getBlockEntity(c)).code());
        p.name = "South transfer"; p.needsName = false;
        for (int dx=2;dx<=6;dx++) for(int y=1;y<=3;y++)
            level.setBlock(c.offset(dx,y,0),Dcs.LCD.get().defaultBlockState().setValue(ScreenBlock.FACING,Direction.SOUTH),3);
        ((ScreenBlockEntity) level.getBlockEntity(c.offset(2,1,0))).main().join(p.code);
        for (int dx=3;dx<=5;dx++) {
            BlockPos pos=c.offset(dx,0,3);
            level.setBlock(pos,Dcs.DESK.get().defaultBlockState().setValue(ScreenBlock.FACING,Direction.SOUTH),3);
            ScreenBlockEntity desk=(ScreenBlockEntity)level.getBlockEntity(pos);
            desk.join(p.code);
            for(int n=3;n<dx;n++) desk.turn();
        }
        String[] tags={"CV-1","CV-2"};
        for(int i=0;i<2;i++) {
            BlockPos pos=new BlockPos(276+i,-60,-20);
            Kind.At at=Kind.at(level,pos);
            String failure=p.link(tags[i],at.kind(),level.dimension(),at.pos(),"Guide");
            if(failure!=null) throw new IllegalStateException(failure);
            p.devices.get(tags[i]).x=240+i*500; p.devices.get(tags[i]).y=420;
        }
        p.pipes.add(new Plant.Pipe("CV-1","CV-2"));
        String error=p.load("rule \"Follow inlet\"\n every 1s\n set CV-2.open to CV-1.open\nend\n",true,"Guide");
        if(error!=null) throw new IllegalStateException(error);
        all.setDirty();
        TfmgPetro.LOG.info("[guide] DCS {} links {} running {}",p.code,p.devices.size(),p.enabled);
    }
    public static void check(ServerLevel l) {
        var screen=(ScreenBlockEntity)l.getBlockEntity(new BlockPos(274,-60,-16));
        var p=Dcs.of(l.getServer()).plant(screen.code());
        TfmgPetro.LOG.info("[guide] DCS {} active={} error={} inlet={} outlet={}",p.code,p.enabled,p.error,p.devices.get("CV-1").values,p.devices.get("CV-2").values);
    }
}
