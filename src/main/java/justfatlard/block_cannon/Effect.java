package justfatlard.block_cannon;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;

/**
 * What a load does when it is fired, as a file in {@code data/<namespace>/cannon_effect/} says it.
 * Everything but {@code loads} may be left out, and what is left out is what any block does.
 *
 * @param loads what it is for: item ids, or item and block tags with a {@code #}
 * @param priority the higher one wins where two files name the same load the same way
 * @param speed how fast it flies beside other loads
 * @param damage what a hit costs at a middling charge; left out, the harder the block the harder the hit
 * @param shove how hard whoever is hit is pushed
 * @param bounces how many times it bounces before it lands
 * @param spray bursts at the muzzle over everything close in front, rather than flying
 * @param wear goes on the head of whoever it hits, if their head is bare
 * @param blast what it blows up with as it lands
 * @param burst what it does to those standing near where it lands
 * @param lands what becomes of the block
 */
public record Effect(List<String> loads, int priority, double speed, Optional<Double> damage, double shove, int bounces,
		boolean spray, boolean wear, Optional<Blast> blast, Optional<Burst> burst, Lands lands) {

	/** Any full block nobody wrote a file for. */
	public static final Effect PLAIN = new Effect(List.of(), 0, 1, Optional.empty(), 0.5, 0, false, false,
		Optional.empty(), Optional.empty(), Lands.PLACED);

	/** What becomes of a load once it has landed. */
	public enum Lands {
		/** Stands where it hit, or drops as an item where it cannot. */
		PLACED,
		/** Drops as an item. */
		DROPPED,
		/** Used up. */
		SPENT;

		static final Codec<Lands> CODEC = Codec.STRING.xmap(name -> valueOf(name.toUpperCase(Locale.ROOT)),
			lands -> lands.name().toLowerCase(Locale.ROOT));
	}

	/**
	 * An explosion, as big as TNT's at 4.
	 *
	 * @param perPowder added for each gunpowder in the charge
	 * @param hurts whether it harms creatures, or only cracks blocks
	 */
	public record Blast(double radius, double perPowder, boolean fire, boolean breaks, boolean hurts) {
		static final Codec<Blast> CODEC = RecordCodecBuilder.create(blast -> blast.group(
			Codec.doubleRange(0, 8).optionalFieldOf("radius", 0.0).forGetter(Blast::radius),
			Codec.doubleRange(0, 1).optionalFieldOf("per_powder", 0.0).forGetter(Blast::perPowder),
			Codec.BOOL.optionalFieldOf("fire", false).forGetter(Blast::fire),
			Codec.BOOL.optionalFieldOf("breaks", true).forGetter(Blast::breaks),
			Codec.BOOL.optionalFieldOf("hurts", true).forGetter(Blast::hurts)
		).apply(blast, Blast::new));

		public double radius(int powder) {
			return radius + perPowder * powder;
		}
	}

	/**
	 * What happens to every creature near where it lands.
	 *
	 * @param freeze seconds of powder snow's cold
	 * @param burn seconds alight
	 * @param douse puts out fires and those on fire
	 * @param cure takes every potion effect off, as milk does
	 */
	public record Burst(double radius, double freeze, double burn, boolean douse, boolean cure, List<Brew> brews) {
		static final Codec<Burst> CODEC = RecordCodecBuilder.create(burst -> burst.group(
			Codec.doubleRange(0, 12).optionalFieldOf("radius", 3.0).forGetter(Burst::radius),
			Codec.doubleRange(0, 60).optionalFieldOf("freeze", 0.0).forGetter(Burst::freeze),
			Codec.doubleRange(0, 60).optionalFieldOf("burn", 0.0).forGetter(Burst::burn),
			Codec.BOOL.optionalFieldOf("douse", false).forGetter(Burst::douse),
			Codec.BOOL.optionalFieldOf("cure", false).forGetter(Burst::cure),
			Brew.CODEC.listOf().optionalFieldOf("effects", List.of()).forGetter(Burst::brews)
		).apply(burst, Burst::new));
	}

	/** A potion effect: its id, how many seconds of it, and its level from 1. */
	public record Brew(String id, double seconds, int level) {
		static final Codec<Brew> CODEC = RecordCodecBuilder.create(brew -> brew.group(
			Codec.STRING.fieldOf("id").forGetter(Brew::id),
			Codec.doubleRange(0, 600).fieldOf("seconds").forGetter(Brew::seconds),
			Codec.intRange(1, 10).optionalFieldOf("level", 1).forGetter(Brew::level)
		).apply(brew, Brew::new));
	}

	public static final Codec<Effect> CODEC = RecordCodecBuilder.create(effect -> effect.group(
		Codec.STRING.listOf(1, 1024).fieldOf("loads").forGetter(Effect::loads),
		Codec.INT.optionalFieldOf("priority", 0).forGetter(Effect::priority),
		Codec.doubleRange(0.1, 2).optionalFieldOf("speed", PLAIN.speed).forGetter(Effect::speed),
		Codec.doubleRange(0, 100).optionalFieldOf("damage").forGetter(Effect::damage),
		Codec.doubleRange(0, 5).optionalFieldOf("shove", PLAIN.shove).forGetter(Effect::shove),
		Codec.intRange(0, 10).optionalFieldOf("bounces", 0).forGetter(Effect::bounces),
		Codec.BOOL.optionalFieldOf("spray", false).forGetter(Effect::spray),
		Codec.BOOL.optionalFieldOf("wear", false).forGetter(Effect::wear),
		Blast.CODEC.optionalFieldOf("blast").forGetter(Effect::blast),
		Burst.CODEC.optionalFieldOf("burst").forGetter(Effect::burst),
		Lands.CODEC.optionalFieldOf("lands", Lands.PLACED).forGetter(Effect::lands)
	).apply(effect, Effect::new));

	/** What a direct hit costs: as written, or by how hard the block is to mine. */
	public double damage(double hardness, int powder) {
		return damage.orElse(Math.clamp(2 + hardness * 1.5, 2, 10)) * Ballistics.force(powder);
	}

	/**
	 * How closely this names a load: 2 by its own id, 1 by a tag it is in, 0 not at all.
	 *
	 * @param tags every tag of the item and its block, without the {@code #}
	 */
	int names(String id, Set<String> tags) {
		if (loads.contains(id)) return 2;
		for (String load : loads) {
			if (load.startsWith("#") && tags.contains(load.substring(1))) return 1;
		}
		return 0;
	}

	/** The one for a load, out of all there are: its own id over a tag, then the higher priority, then the first. */
	static Effect pick(Iterable<Effect> all, String id, Set<String> tags) {
		Effect best = PLAIN;
		int closest = 0;
		for (Effect each : all) {
			int close = each.names(id, tags);
			if (close == 0 || close < closest || close == closest && each.priority <= best.priority) continue;
			best = each;
			closest = close;
		}
		return best;
	}
}
