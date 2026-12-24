"""Fire simulation: flatpak run ... -b --factory-startup -P sim.py -- OUT RES FRAMES KIND SEED THREADS"""
import bpy, sys, os, time, glob, shutil
import numpy as np
a=sys.argv[sys.argv.index('--')+1:]; out,res,frames,kind,seed,threads=a[0],int(a[1]),int(a[2]),a[3],int(a[4]),int(a[5])
big=kind!='small'; calm=kind=='calm'   # calm: a lazy flame for a low flow
bpy.ops.object.select_all(action='SELECT'); bpy.ops.object.delete()
sc=bpy.context.scene; sc.frame_start=1; sc.frame_end=frames; sc.render.fps=24
sc.render.threads_mode='FIXED'; sc.render.threads=threads
W,H=(2.4,5.2) if calm else (3.2,7.5) if big else (1.8,4.2)
bpy.ops.mesh.primitive_cube_add(size=1,location=(0,0,H/2)); dom=bpy.context.object; dom.scale=(W,W,H)
bpy.ops.object.transform_apply(location=False,rotation=False,scale=True)
r=0.30 if big else 0.26
bpy.ops.mesh.primitive_cylinder_add(radius=r,depth=0.16,location=(0,0,0.22)); src=bpy.context.object
bpy.context.view_layer.objects.active=src
m=src.modifiers.new('f','FLUID'); m.fluid_type='FLOW'; f=m.flow_settings
f.flow_type='FIRE'; f.flow_behavior='INFLOW'; f.fuel_amount=2.0 if big else 2.0; f.temperature=1.6; f.density=0.6
f.use_initial_velocity=True; f.velocity_coord=(0,0,3.6 if big else 3.0); f.velocity_random=0.5 if hasattr(f,'velocity_random') else 0
f.surface_distance=0.3; f.subframes=1
t=bpy.data.textures.new('n','CLOUDS'); t.noise_scale=0.22; t.noise_depth=2; t.contrast=2.0; t.intensity=1.15
f.use_texture=True; f.noise_texture=t; f.texture_size=1.0; f.texture_map_type='AUTO'
f.texture_offset=seed*3.1; f.keyframe_insert('texture_offset',frame=1); f.texture_offset=seed*3.1+frames*0.055; f.keyframe_insert('texture_offset',frame=frames)
bpy.context.view_layer.objects.active=dom
m=dom.modifiers.new('d','FLUID'); m.fluid_type='DOMAIN'; d=m.domain_settings
d.domain_type='GAS'; d.resolution_max=res; d.use_adaptive_domain=False
for s in ('front','back','left','right','top'): setattr(d,'use_collision_border_'+s,False)
d.use_adaptive_timesteps=True; d.cfl_condition=3; d.timesteps_max=3; d.timesteps_min=1; d.time_scale=1.0
d.alpha=0.6; d.beta=2.2 if big else 2.6; d.vorticity=0.12
d.burning_rate=0.10 if big else 0.27; d.flame_smoke=0.7; d.flame_vorticity=0.75; d.flame_ignition=1.4; d.flame_max_temp=2.8
if calm:
    f.velocity_coord=(0,0,1.1); f.fuel_amount=1.5; d.burning_rate=0.2; d.vorticity=0.03; d.flame_vorticity=0.25; d.beta=1.5
d.use_dissolve_smoke=True; d.dissolve_speed=26; d.use_dissolve_smoke_log=True
# a breeze that comes and goes
bpy.ops.object.effector_add(type='TURBULENCE',location=(0,0,2)); w=bpy.context.object.field; w.strength=0.6 if big else 0.8; w.size=0.9; w.flow=0; w.seed=seed+1; w.noise=0.5
if calm: w.strength=0.35; w.size=1.4
cache=os.path.join(out,'cache_%s_%d'%(kind,seed)); shutil.rmtree(cache,ignore_errors=True); os.makedirs(cache)
d.cache_directory=cache; d.cache_type='ALL'; d.cache_data_format='OPENVDB'; d.cache_frame_start=1; d.cache_frame_end=frames
bpy.ops.object.select_all(action='DESELECT'); dom.select_set(True); bpy.context.view_layer.objects.active=dom
t0=time.time(); print('BAKE',bpy.ops.fluid.bake_all(),round(time.time()-t0,1),'s')
import openvdb as vdb
files=sorted(glob.glob(cache+'/data/*.vdb')); print('FILES',len(files))
g=vdb.readAllGridMetadata(files[-1]); print('GRIDS',[x.name for x in g])
R=[int(np.ceil(W/H*res-1e-6))]*2+[res]; print('RES',R,list(d.domain_resolution))
print('BBOX',vdb.read(files[-1],'density').evalActiveVoxelBoundingBox())
F=[];D=[];T=[]
def arr(p,n):
    v=vdb.read(p,n); o=np.zeros(R,np.float32); v.copyToArray(o); return o
for p in files:
    F.append(arr(p,'flame').astype(np.float16)); D.append(arr(p,'density').astype(np.float16)); T.append(arr(p,'temperature' if 'temperature' in [x.name for x in g] else 'heat').astype(np.float16))
np.savez(os.path.join(out,'%s_%d.npz'%(kind,seed)),flame=np.array(F),dens=np.array(D),heat=np.array(T))
print('MAX flame',max(float(x.max()) for x in F),'dens',max(float(x.max()) for x in D),'heat',max(float(x.max()) for x in T))
shutil.rmtree(cache,ignore_errors=True)
