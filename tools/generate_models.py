"""Run in Blender background mode. Bake the evaluated mesh, including bevel normals."""
import sys
import struct
import math
from pathlib import Path
import bpy
import bmesh
from mathutils import Vector
ROOT = Path(__file__).resolve().parents[1]
sys.path.insert(0, str(ROOT / 'tools'))
if '--' in sys.argv:
    sys.path.append(sys.argv[sys.argv.index('--') + 1])
import numpy as np
import mapbox_earcut
from shapely.geometry.polygon import orient
from art import ASSETS, PNG, PREVIEW

OUT = ASSETS / 'models'
BLEND = ROOT / 'art/blender'
OUT.mkdir(exist_ok=True)
BLEND.mkdir(exist_ok=True)

def create(name, shape, ink, detail):
    vertices, faces = [], []
    for poly in getattr(shape, 'geoms', [shape]):
        poly = orient(poly.simplify(.55 if detail else 1.8), sign=1)
        rings = [list(r.coords)[:-1] for r in (poly.exterior, *poly.interiors)]
        coords = np.array([((x-128)/256, (128-y)/256) for ring in rings for x,y in ring])
        indices = mapbox_earcut.triangulate_float64(coords, np.cumsum(list(map(len, rings)), dtype=np.uint32))
        base = len(vertices)
        count = len(coords)
        height = .058 if ink else .065
        for z in (-height, height):
            vertices.extend((x,y,z) for x,y in coords)
        for tri in indices.reshape(-1,3):
            a,b,c = (base+int(i) for i in tri)
            faces.extend([(c,b,a), (a+count,b+count,c+count)])
        offset = base
        for ring in rings:
            for i in range(len(ring)):
                a, b = offset+i, offset+(i+1)%len(ring)
                faces.append((a,b,b+count,a+count))
            offset += len(ring)
    mesh = bpy.data.meshes.new(name)
    mesh.from_pydata(vertices, [], faces)
    bm = bmesh.new()
    bm.from_mesh(mesh)
    bmesh.ops.recalc_face_normals(bm, faces=bm.faces[:])
    assert all(e.is_manifold for e in bm.edges)
    bm.to_mesh(mesh)
    bm.free()
    obj = bpy.data.objects.new(name, mesh)
    bpy.context.collection.objects.link(obj)
    for face in mesh.polygons:
        face.use_smooth = True
    bevel = obj.modifiers.new('Rolled edge', 'BEVEL')
    bevel.width = .018 if ink else .009
    bevel.segments = 3 if detail else 1
    bevel.limit_method = 'ANGLE'
    bevel.harden_normals = True
    weighted = obj.modifiers.new('Face normals','WEIGHTED_NORMAL')
    weighted.keep_sharp = True
    bpy.context.view_layer.objects.active = obj
    for modifier in list(obj.modifiers):
        bpy.ops.object.modifier_apply(modifier=modifier.name)
    mesh = obj.data
    uv = mesh.uv_layers.new()
    for loop in mesh.loops:
        p = mesh.vertices[loop.vertex_index].co
        uv.data[loop.index].uv = (p.x+.5,p.y+.5)
    mat = bpy.data.materials.new(name)
    mat.use_nodes = True
    nodes = mat.node_tree.nodes
    shader = nodes.get('Principled BSDF')
    shader.inputs['Roughness'].default_value = .33
    if ink:
        shader.inputs['Roughness'].default_value = .54
        shader.inputs['Base Color'].default_value = (.015,.009,.023,1)
    elif detail:
        texture = nodes.new('ShaderNodeTexImage')
        texture.image = bpy.data.images.load(str(PNG / (name+'_face.png')))
        texture.image.pack()
        texture.location = (-400, 180)
        mat.node_tree.links.new(texture.outputs['Color'], shader.inputs['Base Color'])
    mesh.materials.append(mat)
    mesh.calc_loop_triangles()
    return obj

def export(name, objects):
    with (OUT / (name+'.orm')).open('wb') as stream:
        stream.write(b'ORM1')
        for obj in objects:
            mesh = obj.data
            vertices, indices = {}, []
            for triangle in mesh.loop_triangles:
                for loop in triangle.loops:
                    point = mesh.vertices[mesh.loops[loop].vertex_index].co
                    normal = mesh.corner_normals[loop].vector
                    key = tuple(round(v,6) for v in (*point,*normal))
                    indices.append(vertices.setdefault(key,len(vertices)))
            stream.write(struct.pack('<II',len(vertices),len(indices)))
            for vertex in vertices:
                stream.write(struct.pack('<6f',*vertex))
            stream.write(struct.pack('<%dH'%len(indices),*indices))

def setup_scene():
    scene = bpy.context.scene
    scene.render.engine = 'CYCLES'
    scene.cycles.samples = 16
    scene.cycles.use_denoising = True
    scene.render.resolution_x = 1440
    scene.render.resolution_y = 600
    scene.render.resolution_percentage = 100
    scene.render.image_settings.file_format = 'PNG'
    scene.render.filepath = str(PREVIEW/'physical.png')
    scene.view_settings.view_transform = 'Standard'
    scene.world = bpy.data.worlds.new('Studio')
    scene.world.use_nodes = True
    scene.world.node_tree.nodes['Background'].inputs[0].default_value = (.042,.04,.055,1)
    bpy.ops.object.camera_add(location=(0,0,10))
    scene.camera = bpy.context.object
    scene.camera.data.type = 'ORTHO'
    scene.camera.data.ortho_scale = 4.8
    for position,energy,size in [((-2,4,4),290,4),((3,1,2),95,2),((1,3,-2),200,3)]:
        bpy.ops.object.light_add(type='AREA',location=position)
        light = bpy.context.object
        light.data.energy = energy
        light.data.size = size
        light.rotation_euler = (-Vector(position)).to_track_quat('-Z','Y').to_euler()

def main():
    bpy.ops.wm.read_factory_settings(use_empty=True)
    setup_scene()
    models = {}
    extra = ['heart','spark','shock']
    extended = '--expressions' in sys.argv
    for file in sorted((ROOT/'art/svg').glob('*.svg')):
        name = file.stem
        if (name in extra) != extended:
            continue
        from art import polygon
        import re
        paths = re.findall(r'<path id="(?:ink|face)" .*? d="([^"]+)"',file.read_text())
        from shapely import union_all
        ink, face = (union_all([polygon('M'+s) for s in d.split('M')[1:]]) for d in paths)
        models[name] = [create(name+'_ink',ink,True,True),create(name,face,False,True)]
        export(name,models[name])
        low = [create(name+'_ink_low',ink,True,False),create(name+'_low',face,False,False)]
        export(name+'_low',low)
        for obj in low:
            bpy.data.objects.remove(obj,do_unlink=True)
    for name, pair in models.items():
        group = name.rstrip('0123')
        if group in ['surprisedot','bangdot']:
            group = group[:-3]
        if extended:
            x,y,scale = (extra.index(group)-1)*1.45,0,1.12
        elif group in ['anger','drop','surprise']:
            x,y = {'anger':-1.6,'drop':0,'surprise':1.6}[group], .51
            scale = .94
        elif group in ['gloom','violet']:
            x,y,scale = -1.65 + (group=='violet')*.24, -.51, .88
        elif group=='question':
            x,y,scale = -.52,-.51,.94
        else:
            x,y,scale = {'ba':.46,'ka':1.19,'bang':1.9}[group],-.51,.8
        for obj in pair:
            obj.location = (x,y,0)
            obj.scale = (scale,)*3
            obj.rotation_euler = (.09, -.39 if group!='drop' else .5, 0)
    bpy.context.preferences.filepaths.save_version = 0
    if extended:
        bpy.context.scene.render.filepath = str(PREVIEW/'expressions.png')
    bpy.ops.wm.save_as_mainfile(filepath=str(BLEND/('Expressions.blend' if extended else 'Overreact.blend')))
    bpy.ops.render.render(write_still=True)

if __name__ == '__main__':
    main()
