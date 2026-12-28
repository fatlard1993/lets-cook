package justfatlard.lets_cook;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import justfatlard.pandorical.api.PandoricalApi;

/**
 * Minedew Fishing draws cod, salmon and tropical fish as fillets. The eating stages this mod ships
 * are of the whole fish, so beside it these stand in for them: the same definitions, with the fillet
 * for the fish in every picture.
 */
final class Fillets {
	private Fillets() {}

	private static final int STAGES = 3;

	static void draw() {
		for (String fish : List.of("cod", "cooked_cod", "salmon", "cooked_salmon", "tropical_fish")) {
			// Where Pandorical puts the model of a vanilla item another mod has given a new texture
			fillet("minecraft", fish, "minecraft:item/" + fish, "pandorical:item/minecraft_" + fish, fish);
		}
		for (String fish : List.of("cod", "salmon")) {
			fillet(Main.MOD_ID, "smoked_" + fish, "minecraft:item/cooked_" + fish,
				Main.MOD_ID + ":item/smoked_" + fish + "_fillet", "cooked_" + fish);
		}
	}

	private static void fillet(String namespace, String item, String fishModel, String filletModel, String cut) {
		String definition = "assets/" + namespace + "/items/" + item + ".json";
		register(definition, shipped(definition).replace("\"" + fishModel + "\"", "\"" + filletModel + "\""));
		for (int stage = 0; stage < STAGES; stage++) {
			register("assets/" + namespace + "/models/item/eating/" + item + "_" + stage + ".json",
				"{\"parent\": \"minecraft:item/generated\", \"textures\": {\"layer0\": \""
					+ Main.MOD_ID + ":item/eating/" + cut + "_fillet_" + stage + "\"}}\n");
		}
	}

	private static void register(String path, String json) {
		PandoricalApi.content().registerAsset(path, json.getBytes(StandardCharsets.UTF_8));
	}

	private static String shipped(String path) {
		try (InputStream in = Fillets.class.getResourceAsStream("/" + path)) {
			if (in == null) throw new IllegalStateException("not in the jar: " + path);
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		} catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}
}
