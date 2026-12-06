#!/usr/bin/env python3
"""Photo albums (beta77, N-170): which album each of the image model's 1,000 labels counts towards.

  python3 tools/photos/kinds.py app/src/main/assets/photos/kinds.tflite app/src/main/assets/photos/kinds.txt

The first argument is the model (its label list, ImageNet's 1,000 classes, is packed inside it) or a labels.txt. The output
has one line per label, in the same order, naming its group: animal, food, nature, city, person, document or thing. PRISM adds
the model's scores per group (PhotoKinds.kt) and picks the album; faces (Android's face finder) decide People and
Selfies, and folder and file names decide Screenshots and Screen recordings.

The table below is the whole decision; everything not listed is a "thing" (Home & things).
"""
import sys

# ImageNet's first 398 classes are animals (fish, birds, reptiles, insects, dogs, cats, wild mammals).
ANIMALS = range(0, 398)

FOOD = """
plate guacamole consomme hot pot trifle ice cream ice lolly French loaf bagel pretzel cheeseburger hotdog mashed potato
head cabbage broccoli cauliflower zucchini spaghetti squash acorn squash butternut squash cucumber artichoke bell pepper
cardoon mushroom Granny Smith strawberry orange lemon fig pineapple banana jackfruit custard apple pomegranate carbonara
chocolate sauce dough meat loaf pizza potpie burrito red wine espresso cup eggnog
bakery butcher shop confectionery restaurant soup bowl wok frying pan Crock Pot Dutch oven caldron mixing bowl
coffee mug espresso maker beer bottle beer glass wine bottle goblet cocktail shaker teapot pitcher whiskey jug tray
waffle iron rotisserie plate rack ladle wooden spoon spatula
"""

NATURE = """
alp bubble cliff coral reef geyser lakeside promontory sandbar seashore valley volcano rapeseed daisy yellow lady's slipper
corn acorn hip buckeye coral fungus agaric gyromitra stinkhorn earthstar hen-of-the-woods bolete ear hay
boathouse canoe paddle lifeboat speedboat yawl catamaran trimaran schooner dock breakwater dam pier liner wreck
mountain tent sleeping bag ski snowmobile dogsled bobsled parachute balloon
castle palace monastery stupa megalith cliff dwelling yurt totem pole obelisk triumphal arch dome bell cote thatch
steel arch bridge suspension bridge viaduct lumbermill barn worm fence stone wall greenhouse apiary
"""

CITY = """
streetcar trolleybus cab police van minibus limousine sports car convertible jeep minivan pickup moving van racer
beach wagon passenger car school bus fire engine garbage truck tow truck trailer truck motor scooter moped mountain bike
bicycle-built-for-two tricycle unicycle Model T go-kart golfcart recreational vehicle mobile home ambulance amphibian
freight car electric locomotive steam locomotive bullet train airliner airship warplane space shuttle container ship
aircraft carrier fireboat gondola submarine
traffic light street sign parking meter pay-phone gas pump manhole cover fountain flagpole water tower tile roof
church mosque prison planetarium cinema library bookshop shoe shop toyshop barbershop tobacco shop grocery store
stage theater curtain scoreboard carousel turnstile vending machine cash machine park bench patio picket fence
chainlink fence crane forklift
"""

# beta79 (owner: an admit card was sorted as food, through "menu"): what the model calls printed and written pages,
# cards and screens of text. On test photos of an admit card, an ID card, a receipt and pages these add up to 0.65 or
# more; no ordinary photo went over 0.46.
DOCUMENT = """
web site menu book jacket binder crossword puzzle envelope packet comic book notebook
"""

# Clothes and accessories people wear: a strong sign of a person in the photo, alongside the face finder.
PERSON = """
ballplayer groom scuba diver abaya academic gown apron bikini bonnet bow tie brassiere bulletproof vest cardigan cloak
cowboy hat crash helmet football helmet fur coat gown hair slide hoopskirt jean jersey kimono lab coat lipstick maillot
mask military uniform miniskirt mortarboard neck brace overskirt pajama poncho sarong ski mask sombrero stole suit
sunglass sunglasses sweatshirt swimming trunks trench coat vestment wig Windsor tie bolo tie feather boa necklace
"""


def main(labels_path, out_path):
    if labels_path.endswith(".tflite"):  # TFLite metadata keeps its files in a zip appended to the model
        import zipfile
        text = zipfile.ZipFile(labels_path).read("labels_without_background.txt").decode("utf-8")
    else:
        text = open(labels_path, encoding="utf-8").read()
    labels = [l.strip() for l in text.splitlines() if l.strip()]
    assert len(labels) == 1000, f"expected ImageNet's 1,000 labels, got {len(labels)}"
    groups = ["thing"] * 1000
    for i in ANIMALS:
        groups[i] = "animal"
    for group, block in (("food", FOOD), ("nature", NATURE), ("city", CITY), ("person", PERSON), ("document", DOCUMENT)):
        rest = " " + " ".join(block.split()) + " "
        # Longest names first, each taken out once found, so "acorn squash" never also counts as "acorn". A name used by
        # two labels ("maillot") marks both.
        for name in sorted({labels[i] for i in range(398, 1000)}, key=len, reverse=True):
            if f" {name} " in rest:
                rest = rest.replace(f" {name} ", " ")
                for i in range(398, 1000):
                    if labels[i] == name:
                        assert groups[i] == "thing", f"{name} is in two groups"
                        groups[i] = group
        # Every word in the block must belong to a label: a typo would silently leave a class out.
        assert not rest.split(), f"{group}: words that matched no label: {rest.split()}"
    with open(out_path, "w", encoding="utf-8") as f:
        f.write("\n".join(groups) + "\n")
    counts = {g: groups.count(g) for g in ("animal", "food", "nature", "city", "person", "document", "thing")}
    print(out_path, counts)


if __name__ == "__main__":
    main(sys.argv[1], sys.argv[2])
