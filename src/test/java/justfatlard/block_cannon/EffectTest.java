package justfatlard.block_cannon;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.google.gson.JsonElement;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;

class EffectTest {
	private static final Path SHIPPED = Path.of("src/main/resources/data/block-cannon-justfatlard/cannon_effect");

	private static Effect read(String json) {
		return Effect.CODEC.parse(JsonOps.INSTANCE, JsonParser.parseString(json)).getOrThrow();
	}

	private static Map<String, Effect> shipped() throws IOException {
		Map<String, Effect> all = new TreeMap<>();
		try (Stream<Path> files = Files.list(SHIPPED)) {
			for (Path file : files.toList()) all.put(file.getFileName().toString().replace(".json", ""), read(Files.readString(file)));
		}
		assertTrue(all.size() >= 14, "only found " + all.keySet());
		return all;
	}

	@Test
	void aFileThatSaysNothingButItsLoadsDoesWhatAnyBlockDoes() {
		Effect read = read("{\"loads\":[\"a:b\"]}");
		assertEquals(new Effect(List.of("a:b"), 0, Effect.PLAIN.speed(), Effect.PLAIN.damage(), Effect.PLAIN.shove(), 0,
			false, false, Effect.PLAIN.blast(), Effect.PLAIN.burst(), Effect.Lands.PLACED), read);
	}

	@Test
	void ownIdBeatsATagHoweverHighItsPriority() {
		Effect tag = read("{\"loads\":[\"#a:all\"],\"priority\":9}");
		Effect own = read("{\"loads\":[\"a:b\"]}");
		assertSame(own, Effect.pick(List.of(tag, own), "a:b", Set.of("a:all")));
		assertSame(own, Effect.pick(List.of(own, tag), "a:b", Set.of("a:all")));
		assertSame(tag, Effect.pick(List.of(own, tag), "a:c", Set.of("a:all")));
	}

	@Test
	void thenTheHigherPriorityThenTheFirst() {
		Effect low = read("{\"loads\":[\"a:b\"]}");
		Effect high = read("{\"loads\":[\"a:b\"],\"priority\":1}");
		Effect same = read("{\"loads\":[\"a:b\"],\"damage\":3}");
		assertSame(high, Effect.pick(List.of(low, high), "a:b", Set.of()));
		assertSame(high, Effect.pick(List.of(high, low), "a:b", Set.of()));
		assertSame(low, Effect.pick(List.of(low, same), "a:b", Set.of()));
	}

	@Test
	void aBlockNobodyWroteForIsPlainEvenBesideALowerPriority() {
		assertSame(Effect.PLAIN, Effect.pick(List.of(read("{\"loads\":[\"a:b\"]}")), "a:c", Set.of()));
		Effect humble = read("{\"loads\":[\"a:b\"],\"priority\":-5}");
		assertSame(humble, Effect.pick(List.of(humble), "a:b", Set.of()));
	}

	@Test
	void aPlainBlockHitsByHowHardItIs() {
		assertEquals(2.75, Effect.PLAIN.damage(0.5, 1) * 2, 1.0E-9);
		assertEquals(10, Effect.PLAIN.damage(50, 1) * 2, 1.0E-9);
	}

	@Test
	void everyShippedFileReadsAndNamesNoLoadTwice() throws IOException {
		Map<String, String> named = new TreeMap<>();
		shipped().forEach((file, effect) -> effect.loads().forEach(load -> {
			String other = named.put(load, file);
			assertTrue(other == null, load + " is in both " + other + " and " + file);
		}));
	}

	/** A field spelled wrong is not refused, only never read, so what is written is held against what comes back. */
	@Test
	void everyShippedFieldIsOneThatIsRead() throws IOException {
		for (String file : shipped().keySet()) {
			JsonElement written = JsonParser.parseString(Files.readString(SHIPPED.resolve(file + ".json")));
			Effect effect = Effect.CODEC.parse(JsonOps.INSTANCE, written).getOrThrow();
			JsonElement back = Effect.CODEC.encodeStart(JsonOps.INSTANCE, effect).getOrThrow();
			for (String field : written.getAsJsonObject().keySet()) {
				if (written.getAsJsonObject().get(field).equals(JsonParser.parseString("0"))) continue;
				assertTrue(back.getAsJsonObject().has(field), file + " says " + field + ", which nothing reads");
			}
		}
	}

	@Test
	void theFirstHandfulFeelDifferent() throws IOException {
		Map<String, Effect> all = shipped();
		assertTrue(all.get("slime").bounces() > 0);
		assertTrue(all.get("gravel").spray());
		assertTrue(all.get("pumpkin").wear());
		assertEquals(Effect.Lands.SPENT, all.get("tnt").lands());
		assertEquals(Effect.Lands.DROPPED, all.get("metal").lands());
		assertFalse(all.get("metal").blast().orElseThrow().hurts());
		assertEquals(0, all.get("soft").damage(1, 8));
	}
}
