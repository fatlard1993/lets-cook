package justfatlard.lets_cook.integration;

import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import justfatlard.lets_cook.Main;
import justfatlard.village_quests.api.LessonApi;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * A butcher teaching what the smoker is actually for.
 *
 * <p>Registered with Village Quests when that mod is present. Every lesson is
 * something this mod changed that the game will never mention: that the smoker
 * has stopped taking coal, that smoked meat can be eaten on a full stomach,
 * that a bowl of stew carries the effect its ingredients would have implied,
 * that a barrel in a dark cellar is a cheese press, and that the one dish which
 * poisons you is meant to be cooked twice.
 *
 * <p>Every number below was read off this mod's own source and recipe files
 * rather than its README. The load-bearing one is the second: smoking adds two
 * points of nutrition, which is a bite and not a tier, and the reason to do it
 * is the other half of what it adds.
 *
 * <p>Items are looked up by id at the moment a predicate runs, never while the
 * lesson list is being built. This craft registers from {@code Main} and the
 * cost of being wrong about that ordering is a lesson nobody can ever complete.
 *
 * <p>This class must only be touched behind a mod-loaded check. It refers to
 * Village Quests types directly, so loading it without that mod present throws.
 */
public final class CookingLessons {
	private CookingLessons() {}

	/** Ours, resolved late. Null when something was renamed, which fails a lesson shut rather than loudly. */
	private static Item ours(String path) {
		return BuiltInRegistries.ITEM
			.getOptional(Identifier.fromNamespaceAndPath(Main.MOD_ID, path))
			.orElse(null);
	}

	private static boolean is(ItemStack stack, String path) {
		Item item = ours(path);
		return item != null && stack.is(item);
	}

	/** Anything that came out of a smoker as itself rather than as the cooked form. */
	private static boolean isSmoked(ItemStack stack) {
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return id != null && id.getNamespace().equals(Main.MOD_ID) && id.getPath().startsWith("smoked_");
	}

	/** The always-edible half of the menu, by name, since that is what the rule is written on. */
	private static final Set<String> PUDDINGS = Set.of(
		"fruit_salad", "ice_cream", "berry_ice_cream",
		"melon_ice_cream", "glow_ice_cream", "cookie_ice_cream", "caramel_apple");

	private static boolean isPudding(ItemStack stack) {
		Identifier id = BuiltInRegistries.ITEM.getKey(stack.getItem());
		return id != null && id.getNamespace().equals(Main.MOD_ID) && PUDDINGS.contains(id.getPath());
	}

	private static Predicate<ItemStack> atLeast(Predicate<ItemStack> what, int count) {
		return stack -> what.test(stack) && stack.getCount() >= count;
	}

	public static void register() {
		LessonApi.register(new LessonApi.Craft(
			"lets-cook:kitchen",
			"butcher",
			LessonApi.Policy.standard(),
			lessons(),
			new LessonApi.Openings(
				LessonApi.lines(
					"{former} died, I'm afraid. I'll teach you the rest. ",
					"You were learning from {former}, weren't you? I can take over from here. ",
					"You're {former}'s student! I know what they'd taught you, so let's carry on. "),
				LessonApi.lines(
					"I've got another cooking lesson for you, whenever you like!",
					"Are you ready for your next lesson? Ask me for work.",
					"I've thought of something else to teach you about cooking!"),
				LessonApi.lines(
					"{former} died. Nobody's lit their smoker since.",
					"Did you hear about {former}? They were teaching you to cook, weren't they? I'm so sorry."),
				LessonApi.lines(
					"You know how to cook! Somebody taught you well.",
					"You use wood in your smoker, and not coal. You've had lessons!",
					"{mentor} taught you, didn't they? They're a very good cook.")),
			new LessonApi.Hooks() {
				/**
				 * A butcher hands things over. The barrel lesson is the one that
				 * needs it: a day is a long time to be told about and no time at
				 * all to be handed the end of.
				 */
				@Override
				public void onLesson(ServerPlayer player, ServerLevel world, int beat, LessonApi.Teacher teacher) {
					// As the fourth lesson closes, because the fifth opens "Here is a barrel".
					if (beat == 4) teacher.give(new ItemStack(Items.BARREL));
				}

				@Override
				public void onGraduate(ServerPlayer player, ServerLevel world, LessonApi.Teacher teacher) {
					teacher.give(new ItemStack(Items.SMOKER));
					teacher.says("Here's a smoker of your own. You've learned everything I know!");
					teacher.laterInTheVillage("Somebody's been cooking all day, and it smells so good! I'm hungry now.", 0);
				}
			}));
	}

	private static List<LessonApi.Lesson> lessons() {
		return List.of(
			new LessonApi.Lesson(
				"Would you smoke some meat for me? Put any raw meat or fish in a smoker. You'll need wood to light it, because coal doesn't work any more!",
				"bring {name} one smoked meat or fish. Light the smoker with any wood except spruce",
				"A smoker only burns wood. Coal won't light it!",
				"That smells lovely! A smoker burns any wood except spruce. Spruce is too sticky, and it spoils the taste. Coal and charcoal won't work at all.",
				"Logs burn for longest. Planks work too, but you'll need more of them.",
				null, CookingLessons::isSmoked, 6),

			new LessonApi.Lesson(
				"Smoke five of the same meat for me. Eat one when you're already full, just to see! Then bring me the other four.",
				"bring {name} 4 of the same smoked meat or fish",
				"You can eat smoked meat even when you're full!",
				"Did you try one? You can eat smoked meat even when you're full! You can't do that with cooked meat.",
				"It fills you up a little more than cooked meat, too. It's good to eat just before a fight.",
				null, atLeast(CookingLessons::isSmoked, 4), 6),

			new LessonApi.Lesson(
				"Now we'll make a stew! Put any meat, a carrot and a potato in a wok of water. When it's done, scoop it up with a bowl and bring it to me.",
				"bring {name} a meat stew: cook a meat, a carrot and a potato in a wok of water, and scoop it up with a bowl",
				"Meat stew makes you stronger for 45 seconds.",
				"That looks delicious! Meat stew makes you stronger for 45 seconds, so eat it before you fight.",
				"Other soups help you too. Carrot, potato and beetroot lets you see in the dark. Fish and milk lets you breathe under water. Two baked potatoes and milk make you harder to hurt.",
				null, stack -> is(stack, "meat_stew"), 8),

			new LessonApi.Lesson(
				"Let's make a pudding! Would you bring me a fruit salad, a caramel apple, or any ice cream?",
				"bring {name} a fruit salad, a caramel apple or an ice cream",
				"You can always eat pudding, even when you're full!",
				"There's always room for pudding! You can eat sweet things even when you're full, just like smoked meat.",
				"So if you're going somewhere dangerous, have a pudding first. You'll stay full for longer.",
				null, CookingLessons::isPudding, 8),

			new LessonApi.Lesson(
				"We're going to make cheese! Put a bucket of milk in the barrel I gave you. Then put the barrel somewhere dark under the ground, and leave it for one whole day.",
				"bring {name} a bucket of cheese: leave a bucket of milk in a barrel, in the dark under the ground, for one whole day",
				"Milk turns into cheese in a dark barrel under the ground.",
				"You did it! It has to be under the ground, and it has to be dark. The light must be 7 or less. If there's a torch beside the barrel, you'll only get milk!",
				"You don't have to stay with it. You can go away and come back, and it'll still be ready. You can make beer and wine in a barrel like that, too.",
				null, stack -> is(stack, "cheese_bucket"), 10),

			new LessonApi.Lesson(
				"This is my last lesson, and it's a strange one! Put a crimson fungus, a warped fungus and a nether wart in a wok of water, and scoop it up with a bowl. "
					+ "That's nether chili. Don't eat it, it's poisonous! Cook the whole bowl in a furnace, and bring me what comes out.",
				"bring {name} a nether loaf: make nether chili in a wok of water, with a crimson fungus, a warped fungus and a nether wart, and then cook it in a furnace",
				"Nether chili's poisonous, but a nether loaf is safe!",
				"That's it! Nether chili makes you ill, but when you cook it again, it turns into a loaf, and that's safe to eat.",
				"When you eat a nether loaf, fire can't hurt you for 45 seconds. Take some with you when you go to the Nether!",
				null, stack -> is(stack, "nether_loaf"), 12));
	}
}
