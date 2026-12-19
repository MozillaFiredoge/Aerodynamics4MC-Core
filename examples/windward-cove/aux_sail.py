"""A spring-return auxiliary sail made with Create and Simulated parts."""
from generate import B, I, put, tile
from windborne import stack


def rig(x, y, z):
    """Mount a five-wide trimming sail above the cabin. Coordinates refer to the deck centre."""
    # The lever strongly powers its supporting log. The link on the back transmits that signal.
    put(x+3, y+2, z-1, "lever", face="floor", facing="east", powered=False)
    for px, py, pz, face, receiver in (
        (x+4, y+1, z-1, "east", False),
        (x+2, y+7, z, "up", True),
    ):
        tile(px, py, pz, "create:redstone_link", facing=face, receiver=receiver, powered=False,
             data={"FrequencyFirst": stack("orange_wool"), "FrequencyLast": stack("feather"),
                   "Transmitter": B(not receiver)})

    # Trim 45 degrees to turn the northbound breeze into westward thrust. The spring unwinds
    # and feathers the sail along the bay breeze. Keep the bearing assembled between stops.
    tile(x+3, y+6, z, "create:creative_motor", "create:motor", facing="west", data={"ScrollValue": I(-12)})
    tile(x+2, y+6, z, "simulated:directional_gearshift", facing="up", axis_along_first=True,
         left_powered=False, right_powered=False)
    tile(x+1, y+6, z, "simulated:torsion_spring", facing="west", powered=False, data={"ScrollValue": I(45)})
    tile(x, y+6, z, "create:gearbox", axis="z")
    tile(x, y+7, z, "create:mechanical_bearing", facing="up", data={"ScrollValue": I(2)})
    # Offset the upper cloth to keep the centre of pressure near the centreline at 45 degrees.
    for dz in range(-2, 3):
        for height in range(1 if dz == 2 else 3):
            colour = "orange" if height == 2 else "white"
            put(x, y+8+height, z+dz, "simulated:" + colour + "_symmetric_sail", axis="x")
