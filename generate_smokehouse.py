#!/usr/bin/env python3
"""Generate the village smokehouse templates, one per village biome.

Village Builder builds these when lets-cook is installed beside it: the butcher's
smoker in a stone-floored shed of the village's own wood, its firewood stacked
beside it, a chimney through the back slope with a campfire smoking on top, and
a chest of the butcher's stores.

The firewood follows the mod's own rule: a smoker burns wood and only wood, and
never spruce, whose resin lays soot on the food. So the taiga and snowy sheds,
built of spruce like everything else in those villages, keep birch for the fire.

Format, writer and grid follow village-mail's generate_structures.py (palette
entries {id, properties}, air written into every position above the ground row
so the building carves out what it lands in). Output is byte-for-byte
deterministic: the gzip header carries no mtime and no file name, and blocks are
written in sorted order. Run from the repo root:

    python3 generate_smokehouse.py

Layout, shared by every biome (box 9 x 9 x 7):

    x: 0 . 1 2 3 4 5 6 7 . 8      walls x=1 and x=7, room x=2..6
    z: 0 apron, 1 front wall (door at x=4), 2..4 room, 5 back wall, 6 eave

    back row z=4:  log  log  SMOKER  chest  log      (the smoker faces the door)
    chimney:       x=4 in the back wall, up through the roof, campfire on top
"""

import gzip, io, os, struct

OUT_DIR = os.path.join(os.path.dirname(os.path.abspath(__file__)),
	'src/main/resources/data/lets-cook-justfatlard/structure')

# The DataVersion of the target game's own village templates, whose palette
# entries are {id, properties}: this writes the format the game itself writes.
DATA_VERSION = 5136

LOOT = 'lets-cook-justfatlard:chests/smokehouse'


# -- NBT writer -----------------------------------------------------------

class NBTWriter:
	def __init__(self):
		self.buf = io.BytesIO()

	def write_byte(self, v):  self.buf.write(struct.pack('b', v))
	def write_int(self, v):   self.buf.write(struct.pack('>i', v))

	def write_string(self, s):
		encoded = s.encode('utf-8')
		self.buf.write(struct.pack('>H', len(encoded)))
		self.buf.write(encoded)

	def write_named_tag(self, tag_type, name, value):
		self.write_byte(tag_type)
		self.write_string(name)
		self._write_payload(tag_type, value)

	def _write_payload(self, tag_type, value):
		if tag_type == 1:   self.write_byte(value)
		elif tag_type == 3: self.write_int(value)
		elif tag_type == 8: self.write_string(value)
		elif tag_type == 9:
			list_type, items = value
			self.write_byte(list_type)
			self.write_int(len(items))
			for item in items:
				self._write_payload(list_type, item)
		elif tag_type == 10:
			for child in value:
				self.write_named_tag(*child)
			self.write_byte(0)
		else:
			raise ValueError('unsupported tag type %d' % tag_type)


def write_structure(path, size, palette, blocks):
	root = [
		(3, 'DataVersion', DATA_VERSION),
		(9, 'size', (3, list(size))),
		(9, 'palette', (10, palette)),
		(9, 'blocks', (10, blocks)),
		(9, 'entities', (10, [])),
	]
	w = NBTWriter()
	w.write_named_tag(10, '', root)
	os.makedirs(os.path.dirname(path), exist_ok=True)
	with open(path, 'wb') as fh:
		with gzip.GzipFile(filename='', mode='wb', fileobj=fh, mtime=0) as gz:
			gz.write(w.buf.getvalue())


class Builder:
	"""A fixed box of blocks; a later put() at a position replaces an earlier one."""

	def __init__(self, size):
		self.size = size
		self.palette = []
		self.palette_idx = {}
		self.grid = {}

	def _state(self, name, props):
		key = (name, tuple(sorted((props or {}).items())))
		if key not in self.palette_idx:
			children = [(8, 'id', name)]
			if props:
				children.append((10, 'properties', [(8, k, str(v)) for k, v in sorted(props.items())]))
			self.palette_idx[key] = len(self.palette)
			self.palette.append(children)
		return self.palette_idx[key]

	def put(self, x, y, z, name, props=None, nbt=None):
		sx, sy, sz = self.size
		if not (0 <= x < sx and 0 <= y < sy and 0 <= z < sz):
			raise ValueError('%s at (%d,%d,%d) is outside the box' % (name, x, y, z))
		self.grid[(x, y, z)] = (name, props, nbt)

	def fill(self, x1, y1, z1, x2, y2, z2, name, props=None):
		for x in range(x1, x2 + 1):
			for y in range(y1, y2 + 1):
				for z in range(z1, z2 + 1):
					self.put(x, y, z, name, props)

	def counts(self):
		out = {}
		for name, _, _ in self.grid.values():
			if name != 'minecraft:air':
				out[name] = out.get(name, 0) + 1
		return out

	def save(self, path):
		sx, sy, sz = self.size
		# Air above the ground row, so the building clears whatever it lands in;
		# the ground row itself is left alone where nothing was put.
		for x in range(sx):
			for y in range(1, sy):
				for z in range(sz):
					self.grid.setdefault((x, y, z), ('minecraft:air', None, None))
		blocks = []
		for (x, y, z), (name, props, nbt) in sorted(self.grid.items()):
			children = [(9, 'pos', (3, [x, y, z])), (3, 'state', self._state(name, props))]
			if nbt:
				children.append((10, 'nbt', nbt))
			blocks.append(children)
		write_structure(path, self.size, self.palette, blocks)


# -- Per-biome materials -------------------------------------------------
# The same choices village-mail's post offices and poopsmith's latrines make,
# measured from each biome's vanilla houses: snowy and savanna villages have no
# cobblestone, desert ones no wood in their walls and flat roofs.

BIOMES = {
	'plains': dict(base='minecraft:cobblestone', floor='minecraft:cobblestone',
		wall='minecraft:oak_planks', post='minecraft:oak_log', stairs='minecraft:oak_stairs',
		slab='minecraft:oak_slab', door='minecraft:oak_door', chimney='minecraft:cobblestone',
		firewood='minecraft:oak_log', window=True, roof='gable'),
	'taiga': dict(base='minecraft:cobblestone', floor='minecraft:cobblestone',
		wall='minecraft:spruce_planks', post='minecraft:spruce_log', stairs='minecraft:spruce_stairs',
		slab='minecraft:spruce_slab', door='minecraft:spruce_door', chimney='minecraft:cobblestone',
		firewood='minecraft:birch_log', window=True, roof='gable'),
	'snowy': dict(base='minecraft:spruce_planks', floor='minecraft:spruce_planks',
		wall='minecraft:spruce_planks', post='minecraft:stripped_spruce_log', stairs='minecraft:spruce_stairs',
		slab='minecraft:spruce_slab', door='minecraft:spruce_door', chimney='minecraft:stone_bricks',
		firewood='minecraft:birch_log', window=True, roof='gable'),
	'savanna': dict(base='minecraft:terracotta', floor='minecraft:terracotta',
		wall='minecraft:acacia_planks', post='minecraft:acacia_log', stairs='minecraft:acacia_stairs',
		slab='minecraft:acacia_slab', door='minecraft:acacia_door', chimney='minecraft:terracotta',
		firewood='minecraft:acacia_log', window=True, roof='gable'),
	'desert': dict(base='minecraft:sandstone', floor='minecraft:sandstone',
		wall='minecraft:sandstone', post='minecraft:cut_sandstone', stairs='minecraft:sandstone_stairs',
		slab='minecraft:sandstone_slab', door='minecraft:jungle_door', chimney='minecraft:sandstone',
		firewood='minecraft:jungle_log', window=False, roof='flat'),
}

W, H, D = 9, 9, 7
WX0, WX1, WZ0, WZ1 = 1, 7, 1, 5
RX0, RX1, RZ0, RZ1 = 2, 6, 2, 4
DOOR_X = 4
SMOKER = (4, 1, 4)
CHEST = (5, 1, 4)
CHIMNEY_X, CHIMNEY_Z = 4, WZ1


def stair(facing, half='bottom'):
	return {'facing': facing, 'half': half, 'shape': 'straight', 'waterlogged': 'false'}


def axis_of(name):
	return name.endswith('_log') or name.endswith('_stem')


def build(biome, m):
	b = Builder((W, H, D))

	# y=0: foundation under the walls, floor inside, a step to the door.
	for x in range(WX0, WX1 + 1):
		for z in range(WZ0, WZ1 + 1):
			inside = RX0 <= x <= RX1 and RZ0 <= z <= RZ1
			b.put(x, 0, z, m['floor'] if inside else m['base'])
	b.put(DOOR_X, 0, 0, m['stairs'], stair('south'))

	# y=1..3: walls, posts at the corners, the door, windows.
	for y in range(1, 4):
		for x in range(WX0, WX1 + 1):
			for z in range(WZ0, WZ1 + 1):
				if x in (WX0, WX1) or z in (WZ0, WZ1):
					b.put(x, y, z, m['base'] if y == 1 else m['wall'])
	for x in (WX0, WX1):
		for z in (WZ0, WZ1):
			b.fill(x, 1, z, x, 3, z, m['post'], {'axis': 'y'} if axis_of(m['post']) else None)
	door = {'half': 'lower', 'hinge': 'left', 'open': 'false', 'powered': 'false', 'facing': 'south'}
	b.put(DOOR_X, 1, WZ0, m['door'], door)
	b.put(DOOR_X, 2, WZ0, m['door'], dict(door, half='upper'))
	for x, z, pane in ((DOOR_X - 2, WZ0, 'ew'), (DOOR_X + 2, WZ0, 'ew'), (WX0, 3, 'ns'), (WX1, 3, 'ns')):
		if m['window']:
			props = {'east': 'false', 'west': 'false', 'north': 'false', 'south': 'false', 'waterlogged': 'false'}
			if pane == 'ew':
				props.update(east='true', west='true')
			else:
				props.update(north='true', south='true')
			b.put(x, 2, z, 'minecraft:glass_pane', props)
		else:
			b.put(x, 2, z, 'minecraft:air')

	# The back row: firewood either side, the smoker facing the door, the stores.
	log = {'axis': 'x'}
	for x, y in ((RX0, 1), (RX0, 2), (RX0 + 1, 1), (RX1, 1), (RX1, 2)):
		b.put(x, y, RZ1, m['firewood'], log)
	b.put(*SMOKER, 'minecraft:smoker', {'facing': 'north', 'lit': 'false'})
	b.put(*CHEST, 'minecraft:chest', {'facing': 'north', 'type': 'single', 'waterlogged': 'false'},
		[(8, 'id', 'minecraft:chest'), (8, 'LootTable', LOOT)])
	b.put(RX0, 2, RZ0, 'minecraft:wall_torch', {'facing': 'east'})
	b.put(RX1, 2, RZ0, 'minecraft:wall_torch', {'facing': 'west'})

	if m['roof'] == 'gable':
		top = gable_roof(b, m)
	else:
		top = flat_roof(b, m)

	# The chimney, in the back wall behind the smoker, through the roof, smoking.
	b.fill(CHIMNEY_X, 1, CHIMNEY_Z, CHIMNEY_X, top, CHIMNEY_Z, m['chimney'])
	b.put(CHIMNEY_X, top + 1, CHIMNEY_Z, 'minecraft:campfire',
		{'facing': 'north', 'lit': 'true', 'signal_fire': 'false', 'waterlogged': 'false'})

	path = os.path.join(OUT_DIR, 'smokehouse_%s.nbt' % biome)
	b.save(path)
	return b.counts()


def gable_roof(b, m):
	"""Ridge along x at z=3, one block of overhang all round, a tie beam to hang a lantern from."""
	plank = m['wall']
	for x in range(WX0, WX1 + 1):
		for z in (WZ0, WZ1):
			b.put(x, 4, z, m['post'], {'axis': 'x'})
	for z in range(WZ0, WZ1 + 1):
		for x in (WX0, WX1):
			b.put(x, 4, z, m['post'], {'axis': 'z'})
	for x in range(RX0, RX1 + 1):
		b.put(x, 4, 3, m['post'], {'axis': 'x'})
	b.put(DOOR_X, 3, 3, 'minecraft:lantern', {'hanging': 'true', 'waterlogged': 'false'})

	for step, z in enumerate(range(0, 3)):
		y = 4 + step
		front, back = z, D - 1 - z
		for x in range(W):
			b.put(x, y, front, m['stairs'], stair('south'))
			b.put(x, y, back, m['stairs'], stair('north'))
		if z > 0:
			for x in (0, W - 1):
				b.put(x, y - 1, front, m['stairs'], stair('north', 'top'))
				b.put(x, y - 1, back, m['stairs'], stair('south', 'top'))
	for x in range(W):
		b.put(x, 6, 3, plank)
		b.put(x, 7, 3, m['slab'], {'type': 'bottom', 'waterlogged': 'false'})
	for x in (WX0, WX1):
		for z in range(RZ0, RZ1 + 1):
			b.put(x, 5, z, plank)
	return 7


def flat_roof(b, m):
	"""Desert: a solid deck and a parapet, as vanilla desert houses finish."""
	for x in range(WX0, WX1 + 1):
		for z in range(WZ0, WZ1 + 1):
			b.put(x, 4, z, m['wall'])
			if x in (WX0, WX1) or z in (WZ0, WZ1):
				b.put(x, 5, z, m['slab'], {'type': 'bottom', 'waterlogged': 'false'})
	# Hung under the deck, where a gable roof's tie beam would be.
	b.put(DOOR_X, 3, 3, 'minecraft:lantern', {'hanging': 'true', 'waterlogged': 'false'})
	return 6


if __name__ == '__main__':
	for biome, materials in BIOMES.items():
		counts = build(biome, materials)
		print('smokehouse_%s: %s' % (biome, ', '.join(
			'%s %d' % (k.split(':')[1], v) for k, v in sorted(counts.items(), key=lambda kv: -kv[1]))))
