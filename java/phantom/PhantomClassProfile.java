package phantom;

import java.util.Collection;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;

import com.l2jmega.Config;
import com.l2jmega.commons.random.Rnd;
import com.l2jmega.events.CTF;
import com.l2jmega.events.TvT;
import com.l2jmega.gameserver.data.ItemTable;
import com.l2jmega.gameserver.data.SkillTable;
import com.l2jmega.gameserver.data.SkillTreeTable;
import com.l2jmega.gameserver.geoengine.GeoEngine;
import com.l2jmega.gameserver.instancemanager.CastleManager;
import com.l2jmega.gameserver.model.L2Augmentation;
import com.l2jmega.gameserver.model.L2Party;
import com.l2jmega.gameserver.model.L2Skill;
import com.l2jmega.gameserver.model.L2SkillLearn;
import com.l2jmega.gameserver.model.actor.Creature;
import com.l2jmega.gameserver.model.actor.Summon;
import com.l2jmega.gameserver.model.actor.ai.CtrlIntention;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.base.ClassId;
import com.l2jmega.gameserver.model.entity.Siege;
import com.l2jmega.gameserver.model.entity.Siege.SiegeSide;
import com.l2jmega.gameserver.model.item.instance.ItemInstance;
import com.l2jmega.gameserver.model.item.type.CrystalType;
import com.l2jmega.gameserver.model.item.type.WeaponType;
import com.l2jmega.gameserver.model.location.Location;
import com.l2jmega.gameserver.network.serverpackets.MagicSkillUse;

/**
 * Authentic Lineage 2 Interlude class profile registry and human-like combat AI helpers for Phantoms.
 */
public final class PhantomClassProfile
{
	public enum Archetype
	{
		MAGE,
		ARCHER,
		WARRIOR,
		TANKER,
		DAGGER,
		SUMMONER,
		SUPPORT
	}
	
	public static final class GearSet
	{
		public final int helmet;
		public final int chest;
		public final int legs;
		public final int gloves;
		public final int boots;
		public final int weapon;
		public final int shield;
		
		public GearSet(int helmet, int chest, int legs, int gloves, int boots, int weapon, int shield)
		{
			this.helmet = helmet;
			this.chest = chest;
			this.legs = legs;
			this.gloves = gloves;
			this.boots = boots;
			this.weapon = weapon;
			this.shield = shield;
		}
	}
	
	public static final class Profile
	{
		public final ClassId classId;
		public final Archetype archetype;
		public final int[] openerSkills;
		public final int[] damageSkills;
		public final int[] selfBuffSkills;
		public final int[] summonSkills;
		public final int servitorBuffSkill;
		public final int preferredRange;
		public final GearSet[] gearSets;
		
		public Profile(ClassId classId, Archetype archetype, int[] openerSkills, int[] damageSkills, int[] selfBuffSkills, int[] summonSkills, int servitorBuffSkill, int preferredRange, GearSet... gearSets)
		{
			this.classId = classId;
			this.archetype = archetype;
			this.openerSkills = openerSkills;
			this.damageSkills = damageSkills;
			this.selfBuffSkills = selfBuffSkills;
			this.summonSkills = summonSkills;
			this.servitorBuffSkill = servitorBuffSkill;
			this.preferredRange = preferredRange;
			this.gearSets = gearSets;
		}
		
		public boolean isRanged()
		{
			return archetype == Archetype.MAGE || archetype == Archetype.ARCHER || archetype == Archetype.SUMMONER || archetype == Archetype.SUPPORT;
		}
	}
	
	// Authentic Interlude armor/weapon sets (S grade + DC Robe variation for Mages/Healers)
	private static final GearSet SET_MAGE_DC = new GearSet(512, 2407, 0, 5767, 5779, 6608, 6377);         // Dark Crystal Robe + Arcana Mace (Acumen) + Shield
	private static final GearSet SET_MAGE_MA = new GearSet(6386, 6383, 0, 6384, 6385, 6608, 6377);        // Major Arcana Robe + Circlet + Arcana Mace (Acumen) + Shield
	private static final GearSet SET_ARCHER_DRAC = new GearSet(6382, 6379, 0, 6380, 6381, 7577, 0);       // Draconic Leather + Helmet + Draconic Bow (Focus)
	private static final GearSet SET_ARCHER_DRAC2 = new GearSet(6382, 6379, 0, 6380, 6381, 7577, 0);      // Draconic Leather + Helmet + Draconic Bow (Focus)
	private static final GearSet SET_DAGGER_DRAC = new GearSet(6382, 6379, 0, 6380, 6381, 6590, 0);       // Draconic Leather + Helmet + Angel Slayer (Crt. Damage)
	private static final GearSet SET_DUELIST_IC = new GearSet(6378, 6373, 6374, 6375, 6376, 6580, 0);     // Imperial Crusader + Helmet + Tallum*Dark Legion
	private static final GearSet SET_TITAN_IC = new GearSet(6378, 6373, 6374, 6375, 6376, 6607, 0);       // Imperial Crusader + Helmet + Heaven's Divider (Focus)
	private static final GearSet SET_TANK_IC = new GearSet(6378, 6373, 6374, 6375, 6376, 6583, 6377);     // Imperial Crusader + Helmet + Forgotten Blade (Focus) + Shield
	private static final GearSet SET_TANK_IC_BLUNT = new GearSet(6378, 6373, 6374, 6375, 6376, 6585, 6377); // Imperial Crusader + Helmet + Basalt Battlehammer (Health) + Shield
	private static final GearSet SET_WARLORD_IC = new GearSet(6378, 6373, 6374, 6375, 6376, 6599, 0);     // Imperial Crusader + Helmet + Saint Spear (Health)
	private static final GearSet SET_TYRANT_DRAC = new GearSet(6382, 6379, 0, 6380, 6381, 6602, 0);       // Draconic Leather + Helmet + Demon Splinter (Focus)
	private static final GearSet SET_SUPPORT_DC = new GearSet(512, 2407, 0, 5767, 5779, 6608, 6377);      // Dark Crystal Robe + Arcana Mace (Acumen) + Shield
	
	// Thread-safe Anti-Zerg counter: target objectId -> number of Phantoms currently targeting it
	private static final ConcurrentHashMap<Integer, AtomicInteger> TARGET_ATTACKERS = new ConcurrentHashMap<>();
	private static final int MAX_ATTACKERS_BEFORE_PENALTY = 3;
	
	// Archetype buffer sets (strictly separated; capped by Config.BUFFS_MAX_AMOUNT)
	private static final int[] BUFFS_FIGHTER =
	{
		1068, // Might
		1040, // Shield
		1204, // Wind Walk
		1086, // Haste
		1077, // Focus
		1242, // Death Whisper
		1240, // Guidance
		1268, // Vampiric Rage
		1036, // Magic Barrier
		1045, // Bless the Body
		1062, // Berserker Spirit
		1363, // Chant of Victory
		264,  // Song of Earth
		267,  // Song of Warding
		268,  // Song of Wind
		269,  // Song of Hunter
		271,  // Dance of the Warrior
		274,  // Dance of Fire
		275,  // Dance of Fury
		310   // Dance of the Vampire
	};
	
	private static final int[] BUFFS_TANKER =
	{
		1068, // Might
		1040, // Shield
		1204, // Wind Walk
		1086, // Haste
		1077, // Focus
		1242, // Death Whisper
		1240, // Guidance
		1268, // Vampiric Rage
		1036, // Magic Barrier
		1045, // Bless the Body
		1243, // Bless Shield
		1304, // Advanced Block
		1363, // Chant of Victory
		264,  // Song of Earth
		267,  // Song of Warding
		268,  // Song of Wind
		304,  // Song of Vitality
		271,  // Dance of the Warrior
		274,  // Dance of Fire
		275   // Dance of Fury
	};
	
	private static final int[] BUFFS_ARCHER =
	{
		1068, // Might
		1040, // Shield
		1204, // Wind Walk
		1086, // Haste
		1077, // Focus
		1242, // Death Whisper
		1240, // Guidance
		1036, // Magic Barrier
		1045, // Bless the Body
		1062, // Berserker Spirit
		1363, // Chant of Victory
		264,  // Song of Earth
		267,  // Song of Warding
		268,  // Song of Wind
		269,  // Song of Hunter
		349,  // Song of Renewal
		271,  // Dance of the Warrior
		274,  // Dance of Fire
		275,  // Dance of Fury
		304   // Song of Vitality
	};
	
	private static final int[] BUFFS_MAGE =
	{
		1059, // Empower
		1085, // Acumen
		1303, // Wild Magic
		1078, // Concentration
		1040, // Shield
		1204, // Wind Walk
		1036, // Magic Barrier
		1045, // Bless the Body
		1048, // Bless the Soul
		1062, // Berserker Spirit
		1389, // Greater Shield
		1413, // Magnus' Chant
		264,  // Song of Earth
		267,  // Song of Warding
		268,  // Song of Wind
		304,  // Song of Vitality
		349,  // Song of Renewal
		273,  // Dance of the Mystic
		276,  // Dance of Concentration
		365   // Dance of Siren
	};
	
	private static final Map<ClassId, Profile> PROFILES = new EnumMap<>(ClassId.class);
	
	public static final ClassId[] ALL_COMBAT_CLASSES =
	{
		ClassId.ARCHMAGE,
		ClassId.MYSTIC_MUSE,
		ClassId.STORM_SCREAMER,
		ClassId.SOULTAKER,
		ClassId.SAGGITARIUS,
		ClassId.MOONLIGHT_SENTINEL,
		ClassId.GHOST_SENTINEL,
		ClassId.DUELIST,
		ClassId.DREADNOUGHT,
		ClassId.TITAN,
		ClassId.GRAND_KHAVATARI,
		ClassId.PHOENIX_KNIGHT,
		ClassId.HELL_KNIGHT,
		ClassId.EVAS_TEMPLAR,
		ClassId.SHILLIEN_TEMPLAR,
		ClassId.ADVENTURER,
		ClassId.WIND_RIDER,
		ClassId.GHOST_HUNTER,
		ClassId.ARCANA_LORD,
		ClassId.ELEMENTAL_MASTER,
		ClassId.SPECTRAL_MASTER,
		ClassId.DOMINATOR,
		ClassId.CARDINAL
	};
	
	static
	{
		// Mages
		register(new Profile(ClassId.ARCHMAGE, Archetype.MAGE,
			new int[] { 1083, 1263 },                 // Surrender to Fire, Curse Gloom
			new int[] { 1230, 1339, 1234 },           // Prominence, Fire Vortex, Vampiric Claw
			new int[] { 337, 1232 },                  // Arcane Power, Blazing Skin
			new int[0], 0, 850, SET_MAGE_DC, SET_MAGE_MA));
		register(new Profile(ClassId.MYSTIC_MUSE, Archetype.MAGE,
			new int[] { 1071, 1263 },                 // Surrender to Water, Curse Gloom
			new int[] { 1235, 1340, 1236 },           // Hydro Blast, Ice Vortex, Frost Bolt
			new int[] { 337, 1238 },                  // Arcane Power, Freezing Skin
			new int[0], 0, 850, SET_MAGE_DC, SET_MAGE_MA));
		register(new Profile(ClassId.STORM_SCREAMER, Archetype.MAGE,
			new int[] { 1074, 1263 },                 // Surrender to Wind, Curse Gloom
			new int[] { 1239, 1341, 1343, 1234 },     // Hurricane, Wind Vortex, Dark Vortex, Vampiric Claw
			new int[] { 337 },                        // Arcane Power
			new int[0], 0, 850, SET_MAGE_DC, SET_MAGE_MA));
		register(new Profile(ClassId.SOULTAKER, Archetype.MAGE,
			new int[] { 1263, 1269, 1164 },           // Curse Gloom, Curse Disease, Curse Weakness
			new int[] { 1148, 1234, 1170, 1343 },     // Death Spike, Vampiric Claw, Anchor, Dark Vortex
			new int[] { 337, 1262 },                  // Arcane Power, Transfer Pain
			new int[0], 0, 850, SET_MAGE_DC, SET_MAGE_MA));
		
		// Archers
		register(new Profile(ClassId.SAGGITARIUS, Archetype.ARCHER,
			new int[] { 101, 354 },                   // Stun Shot, Hamstring Shot
			new int[] { 343, 19, 24 },                // Lethal Shot, Double Shot, Burst Shot
			new int[] { 99, 4, 111, 131, 313 },       // Rapid Shot, Dash, Ultimate Evasion, Hawk Eye, Snipe
			new int[0], 0, 850, SET_ARCHER_DRAC, SET_ARCHER_DRAC2));
		register(new Profile(ClassId.MOONLIGHT_SENTINEL, Archetype.ARCHER,
			new int[] { 101, 354 },                   // Stun Shot, Hamstring Shot
			new int[] { 343, 19, 24 },                // Lethal Shot, Double Shot, Burst Shot
			new int[] { 99, 4, 111, 413 },            // Rapid Shot, Dash, Ultimate Evasion, Rapid Fire
			new int[0], 0, 850, SET_ARCHER_DRAC, SET_ARCHER_DRAC2));
		register(new Profile(ClassId.GHOST_SENTINEL, Archetype.ARCHER,
			new int[] { 101, 354, 105 },              // Stun Shot, Hamstring Shot, Freezing Strike
			new int[] { 343, 19, 24 },                // Lethal Shot, Double Shot, Burst Shot
			new int[] { 99, 111, 414 },               // Rapid Shot, Ultimate Evasion, Dead Eye
			new int[0], 0, 850, SET_ARCHER_DRAC, SET_ARCHER_DRAC2));
		
		// Warriors / Bruisers
		register(new Profile(ClassId.DUELIST, Archetype.WARRIOR,
			new int[] { 345, 7 },                     // Sonic Rage, Sonic Storm
			new int[] { 261, 6, 1, 260 },             // Triple Sonic Slash, Sonic Blaster, Triple Slash, Hammer Crush
			new int[] { 297, 8 },                     // Duelist Spirit, Sonic Focus
			new int[0], 0, 140, SET_DUELIST_IC));
		register(new Profile(ClassId.DREADNOUGHT, Archetype.WARRIOR,
			new int[] { 362, 48, 347 },               // Armor Crush, Thunder Storm, Earthquake
			new int[] { 36, 17, 29 },                 // Whirlwind, Force Blaster, Iron Punch
			new int[] { 121, 130, 312 },              // Battle Roar, Thrill Fight, Vicious Stance
			new int[0], 0, 140, SET_WARLORD_IC));
		register(new Profile(ClassId.TITAN, Archetype.WARRIOR,
			new int[] { 362, 347, 190 },              // Armor Crush, Earthquake, Fatal Strike
			new int[] { 315, 255, 190 },              // Crush of Doom, Power Smash, Fatal Strike
			new int[] { 176, 139, 420, 121 },         // Frenzy, Guts, Zealot, Battle Roar
			new int[0], 0, 140, SET_TITAN_IC));
		register(new Profile(ClassId.GRAND_KHAVATARI, Archetype.WARRIOR,
			new int[] { 35, 346, 284 },               // Force Storm, Raging Force, Hurricane Assault
			new int[] { 281, 280, 284 },              // Soul Breaker, Burning Fist, Hurricane Assault
			new int[] { 420, 298, 222 },              // Zealot, Rabbit Spirit Totem, Fury Fists
			new int[0], 0, 140, SET_TYRANT_DRAC));
		
		// Tankers (3rd Class Interlude)
		register(new Profile(ClassId.PHOENIX_KNIGHT, Archetype.TANKER,
			new int[] { 28, 92, 18 },                 // Aggression, Shield Stun, Aura of Hate
			new int[] { 400, 92 },                    // Tribunal, Shield Stun
			new int[] { 110, 368, 322, 341, 406 },    // Ultimate Defense, Vengeance, Shield Fortress, Touch of Life, Angelic Icon
			new int[0], 0, 140, SET_TANK_IC, SET_TANK_IC_BLUNT));
		register(new Profile(ClassId.HELL_KNIGHT, Archetype.TANKER,
			new int[] { 28, 92, 18 },                 // Aggression, Shield Stun, Aura of Hate
			new int[] { 401, 92 },                    // Judgment, Shield Stun
			new int[] { 110, 368, 322 },              // Ultimate Defense, Vengeance, Shield Fortress
			new int[] { 283 },                        // Summon Dark Panther
			0, 140, SET_TANK_IC, SET_TANK_IC_BLUNT));
		register(new Profile(ClassId.EVAS_TEMPLAR, Archetype.TANKER,
			new int[] { 28, 92, 18 },                 // Aggression, Shield Stun, Aura of Hate
			new int[] { 400, 92 },                    // Tribunal, Shield Stun
			new int[] { 110, 368, 322, 341, 67, 10, 449 }, // UD, Vengeance, Shield Fortress, ToL, Life/Storm/Attractive Cubics
			new int[0], 0, 140, SET_TANK_IC, SET_TANK_IC_BLUNT));
		register(new Profile(ClassId.SHILLIEN_TEMPLAR, Archetype.TANKER,
			new int[] { 28, 92, 18, 279 },            // Aggression, Shield Stun, Aura of Hate, Lightning Strike
			new int[] { 401, 92, 279 },               // Judgment, Shield Stun, Lightning Strike
			new int[] { 110, 368, 322, 33, 22, 278 }, // UD, Vengeance, Shield Fortress, Phantom/Vampiric/Viper Cubics
			new int[0], 0, 140, SET_TANK_IC, SET_TANK_IC_BLUNT));
		
		// Daggers
		register(new Profile(ClassId.ADVENTURER, Archetype.DAGGER,
			new int[] { 358 },                        // Bluff
			new int[] { 263, 30, 344, 15 },           // Deadly Blow, Backstab, Lethal Blow, Charm
			new int[] { 4, 111, 412, 356 },           // Dash, Ultimate Evasion, Sand Bomb, Focus Chance
			new int[0], 0, 120, SET_DAGGER_DRAC));
		register(new Profile(ClassId.WIND_RIDER, Archetype.DAGGER,
			new int[] { 358, 12 },                    // Bluff, Switch
			new int[] { 263, 30, 344, 11 },           // Deadly Blow, Backstab, Lethal Blow, Trick
			new int[] { 4, 111 },                     // Dash, Ultimate Evasion
			new int[0], 0, 120, SET_DAGGER_DRAC));
		register(new Profile(ClassId.GHOST_HUNTER, Archetype.DAGGER,
			new int[] { 358, 105 },                   // Bluff, Freezing Strike
			new int[] { 263, 30, 344, 122 },          // Deadly Blow, Backstab, Lethal Blow, Hex
			new int[] { 4, 111 },                     // Dash, Ultimate Evasion
			new int[0], 0, 120, SET_DAGGER_DRAC));
		
		// Summoners (3rd Class Interlude)
		register(new Profile(ClassId.ARCANA_LORD, Archetype.SUMMONER,
			new int[] { 1263, 1349 },                 // Curse Gloom, Final Servitor
			new int[] { 1234 },                       // Vampiric Claw
			new int[] { 1262, 1346 },                 // Transfer Pain, Warrior Servitor
			new int[] { 1406, 1276 },                 // Summon Feline King, Summon Kai the Cat
			1346, 750, SET_MAGE_DC, SET_MAGE_MA));
		register(new Profile(ClassId.ELEMENTAL_MASTER, Archetype.SUMMONER,
			new int[] { 1263, 1349 },                 // Curse Gloom, Final Servitor
			new int[] { 1234 },                       // Vampiric Claw
			new int[] { 1262, 1347 },                 // Transfer Pain, Wizard Servitor
			new int[] { 1407, 1277 },                 // Summon Magnus the Unicorn, Summon Merrow the Unicorn
			1347, 750, SET_MAGE_DC, SET_MAGE_MA));
		register(new Profile(ClassId.SPECTRAL_MASTER, Archetype.SUMMONER,
			new int[] { 1263, 1349 },                 // Curse Gloom, Final Servitor
			new int[] { 1234 },                       // Vampiric Claw
			new int[] { 1262, 1346 },                 // Transfer Pain, Warrior Servitor
			new int[] { 1408, 1333 },                 // Summon Spectral Lord, Summon Nightshade
			1346, 750, SET_MAGE_DC, SET_MAGE_MA));
		
		// Support / Mystic
		register(new Profile(ClassId.DOMINATOR, Archetype.SUPPORT,
			new int[] { 1245, 1367, 1263 },           // Steal Essence, Seal of Disease, Curse Gloom
			new int[] { 1245, 1246, 1234 },           // Steal Essence, Seal of Silence, Vampiric
			new int[] { 337, 1363 },                  // Arcane Power, Chant of Victory
			new int[0], 0, 750, SET_SUPPORT_DC, SET_MAGE_MA));
		register(new Profile(ClassId.CARDINAL, Archetype.SUPPORT,
			new int[] { 1028 },                       // Might of Heaven
			new int[] { 1028 },                       // Might of Heaven (heal handled separately)
			new int[] { 1418 },                       // Celestial Shield
			new int[0], 0, 750, SET_SUPPORT_DC, SET_MAGE_MA));
	}
	
	private static void register(Profile profile)
	{
		PROFILES.put(profile.classId, profile);
	}
	
	public static Profile getProfile(ClassId classId)
	{
		return PROFILES.getOrDefault(classId, PROFILES.get(ClassId.ARCHMAGE));
	}
	
	public static ClassId getRandomCombatClass()
	{
		final int wMages = Config.PHANTOM_WEIGHT_MAGES;
		final int wArchers = Config.PHANTOM_WEIGHT_ARCHERS;
		final int wDaggers = Config.PHANTOM_WEIGHT_DAGGERS;
		final int wFighters = Config.PHANTOM_WEIGHT_FIGHTERS;
		final int wTanks = Config.PHANTOM_WEIGHT_TANKS;
		final int wSupports = Config.PHANTOM_WEIGHT_SUPPORTS;
		final int wSummoners = Config.PHANTOM_WEIGHT_SUMMONERS;
		final int total = wMages + wArchers + wDaggers + wFighters + wTanks + wSupports + wSummoners;
		
		// Safe uniform fallback if all weights are <= 0 (avoids IllegalArgumentException)
		if (total <= 0)
			return ALL_COMBAT_CLASSES[Rnd.get(ALL_COMBAT_CLASSES.length)];
		
		int roll = Rnd.get(total);
		if (roll < wMages)
			return pickRandomFromArchetype(Archetype.MAGE);
		roll -= wMages;
		if (roll < wArchers)
			return pickRandomFromArchetype(Archetype.ARCHER);
		roll -= wArchers;
		if (roll < wDaggers)
			return pickRandomFromArchetype(Archetype.DAGGER);
		roll -= wDaggers;
		if (roll < wFighters)
			return pickRandomFromArchetype(Archetype.WARRIOR);
		roll -= wFighters;
		if (roll < wTanks)
			return pickRandomFromArchetype(Archetype.TANKER);
		roll -= wTanks;
		if (roll < wSupports)
			return pickRandomFromArchetype(Archetype.SUPPORT);
		return pickRandomFromArchetype(Archetype.SUMMONER);
	}
	
	private static ClassId pickRandomFromArchetype(Archetype archetype)
	{
		int count = 0;
		for (ClassId id : ALL_COMBAT_CLASSES)
		{
			if (getProfile(id).archetype == archetype)
				count++;
		}
		if (count == 0)
			return ALL_COMBAT_CLASSES[Rnd.get(ALL_COMBAT_CLASSES.length)];
		int target = Rnd.get(count);
		for (ClassId id : ALL_COMBAT_CLASSES)
		{
			if (getProfile(id).archetype == archetype && target-- == 0)
				return id;
		}
		return ALL_COMBAT_CLASSES[Rnd.get(ALL_COMBAT_CLASSES.length)];
	}
	
	public static int humanDelay(int minMs, int maxMs)
	{
		return Rnd.get(minMs, maxMs);
	}
	
	/**
	 * Teaches the phantom all authentic passive & active skills for its real Interlude ClassId.
	 */
	public static void applyNativeSkills(PhantomOld player)
	{
		final Collection<L2SkillLearn> skills = SkillTreeTable.getInstance().getAllAvailableSkills(player, player.getClassId());
		for (L2SkillLearn learn : skills)
		{
			final L2Skill skill = SkillTable.getInstance().getInfo(learn.getId(), learn.getLevel());
			if (skill != null)
				player.addSkill(skill, false);
		}
		player.sendSkillList();
	}
	
	/**
	 * Equips authentic armor, weapon, shield, exact-grade shots, arrows (bows) and crystals (summoners).
	 */
	public static void equipClassSet(PhantomOld player)
	{
		final Profile profile = getProfile(player.getClassId());
		final GearSet set;
		if (profile.archetype == Archetype.MAGE || profile.archetype == Archetype.SUPPORT || profile.archetype == Archetype.SUMMONER)
			set = (Rnd.get(100) < Config.PHANTOM_MAGE_DC_CHANCE) ? SET_MAGE_DC : SET_MAGE_MA; // Configurable DC vs MA with Arcana Mace (Acumen) + Shield
		else
			set = profile.gearSets[Rnd.get(profile.gearSets.length)];
		
		if (set.helmet > 0)
			equipDummy(player, set.helmet);
		equipDummy(player, set.chest);
		if (set.legs > 0)
			equipDummy(player, set.legs);
		equipDummy(player, set.gloves);
		equipDummy(player, set.boots);
		if (set.shield > 0)
			equipDummy(player, set.shield);
		
		final ItemInstance weapon = equipDummy(player, set.weapon);
		if (weapon != null)
		{
			if (Rnd.get(100) < 30 && Config.PHANTOM_PLAYERS_ARGUMENT_ANIM)
				weapon.setAugmentation(new L2Augmentation(1067847165, 3250, 1));
			weapon.setEnchantLevel(Rnd.get(Config.PHANTOM_PLAYERS_ENCHANT_MIN, Config.PHANTOM_PLAYERS_ENCHANT_MAX));
		}
		
		if (Config.ALLOW_PHANTOM_FACE && !Config.LIST_PHANTOM_FACE.isEmpty())
			equipDummy(player, Config.LIST_PHANTOM_FACE.get(Rnd.get(Config.LIST_PHANTOM_FACE.size())));
		if (Config.ALLOW_PHANTOM_HAIR && !Config.LIST_PHANTOM_HAIR.isEmpty())
			equipDummy(player, Config.LIST_PHANTOM_HAIR.get(Rnd.get(Config.LIST_PHANTOM_HAIR.size())));
		
		equipShotsAndArrows(player, profile, weapon);
	}
	
	private static ItemInstance equipDummy(PhantomOld player, int itemId)
	{
		if (itemId <= 0)
			return null;
		final ItemInstance item = ItemTable.getInstance().createDummyItem(itemId);
		if (item == null)
			return null;
		player.getInventory().equipItemAndRecord(item);
		return item;
	}
	
	public static void equipShotsAndArrows(PhantomOld player, Profile profile, ItemInstance weapon)
	{
		final CrystalType grade = weapon != null ? weapon.getItem().getCrystalType() : CrystalType.S;
		final boolean isMageWeapon = profile.archetype == Archetype.MAGE || profile.archetype == Archetype.SUPPORT || profile.archetype == Archetype.SUMMONER;
		
		final int shotId = getShotId(grade, isMageWeapon);
		if (shotId > 0)
		{
			player.getInventory().addItem("PhantomShot", shotId, 20000, player, null);
			player.addAutoSoulShot(shotId);
			player.rechargeShots(true, true);
		}
		
		if (weapon != null && weapon.getItemType() == WeaponType.BOW)
		{
			final int arrowId = getArrowId(grade);
			if (arrowId > 0)
				player.getInventory().addItem("PhantomArrow", arrowId, 20000, player, null);
		}
		
		if (profile.archetype == Archetype.SUMMONER || profile.classId == ClassId.HELL_KNIGHT)
		{
			// Crystals (A/S) + Beast Soulshots/Spiritshots for servitor / Dark Panther
			player.getInventory().addItem("PhantomCrystal", 1461, 500, player, null);
			player.getInventory().addItem("PhantomCrystal", 1462, 500, player, null);
			player.getInventory().addItem("PhantomBeastShot", 6645, 10000, player, null);
			player.getInventory().addItem("PhantomBeastShot", 6647, 10000, player, null);
		}
	}
	
	private static int getShotId(CrystalType grade, boolean blessedSpirit)
	{
		switch (grade)
		{
			case D:
				return blessedSpirit ? 3948 : 1463;
			case C:
				return blessedSpirit ? 3949 : 1464;
			case B:
				return blessedSpirit ? 3950 : 1465;
			case A:
				return blessedSpirit ? 3951 : 1466;
			case S:
			default:
				return blessedSpirit ? 3952 : 1467;
		}
	}
	
	private static int getArrowId(CrystalType grade)
	{
		switch (grade)
		{
			case D:
				return 1341;
			case C:
				return 1342;
			case B:
				return 1343;
			case A:
				return 1344;
			case S:
			default:
				return 1345;
		}
	}
	
	/**
	 * Applies archetype-appropriate buffs strictly bounded by Config.BUFFS_MAX_AMOUNT.
	 */
	public static void applyArchetypeBuffs(Creature target, Archetype archetype)
	{
		if (target == null)
			return;
		
		final int[] buffIds;
		switch (archetype)
		{
			case ARCHER:
				buffIds = BUFFS_ARCHER;
				break;
			case TANKER:
				buffIds = BUFFS_TANKER;
				break;
			case MAGE:
			case SUMMONER:
			case SUPPORT:
				buffIds = BUFFS_MAGE;
				break;
			case WARRIOR:
			case DAGGER:
			default:
				buffIds = BUFFS_FIGHTER;
				break;
		}
		
		final int maxBuffs = Math.max(1, Config.BUFFS_MAX_AMOUNT);
		int applied = target.getBuffCount();
		for (int skillId : buffIds)
		{
			if (applied >= maxBuffs)
				break;
			if (target.getFirstEffect(skillId) != null)
				continue;
			final L2Skill skill = SkillTable.getInstance().getInfo(skillId, SkillTable.getInstance().getMaxLevel(skillId));
			if (skill != null)
			{
				skill.getEffects(target, target);
				applied++;
			}
		}
	}
	
	/**
	 * Ensures a Phantom Summoner keeps its official Interlude servitor summoned, buffed, and healed.
	 */
	public static void maintainSummonerPet(PhantomOld player, Profile profile)
	{
		if ((profile.archetype != Archetype.SUMMONER && profile.classId != ClassId.HELL_KNIGHT) || !player.isOnline() || player.isDead())
			return;
		
		Summon pet = player.getPet();
		if (pet == null || pet.isDead())
		{
			for (int summonSkillId : profile.summonSkills)
			{
				final L2Skill skill = player.getSkill(summonSkillId);
				if (skill != null && !player.isSkillDisabled(skill))
				{
					player.useMagic(skill, true, false);
					break;
				}
			}
			return;
		}
		
		// Dark Panther only needs periodic combat buffs (no Servitor Heal / Transfer Pain)
		if (profile.classId == ClassId.HELL_KNIGHT)
		{
			final long now = System.currentTimeMillis();
			if (now - player.getLastCombatBuffCheck() > 30000L)
			{
				player.setLastCombatBuffCheck(now);
				applyArchetypeBuffs(pet, Archetype.WARRIOR);
			}
			return;
		}
		
		final long now = System.currentTimeMillis();
		// Heal servitor when HP < 60%
		if (pet.getCurrentHp() < pet.getMaxHp() * 0.60 && now - player.getLastServitorHeal() > 3500L)
		{
			final L2Skill heal = player.getSkill(1127); // Servitor Heal
			if (heal != null && !player.isSkillDisabled(heal) && player.getCurrentMp() >= heal.getMpConsume())
			{
				player.setLastServitorHeal(now);
				player.setTarget(pet);
				player.useMagic(heal, true, false);
			}
		}
		
		// Keep Transfer Pain (1262) active
		final L2Skill tp = player.getSkill(1262);
		if (tp != null && player.getFirstEffect(1262) == null)
			player.useMagic(tp, true, false);
		
		// Buff servitor periodically
		if (now - player.getLastCombatBuffCheck() > 30000L)
		{
			player.setLastCombatBuffCheck(now);
			applyArchetypeBuffs(pet, Archetype.WARRIOR);
			if (profile.servitorBuffSkill > 0)
			{
				final L2Skill sBuff = player.getSkill(profile.servitorBuffSkill);
				if (sBuff != null && pet.getFirstEffect(profile.servitorBuffSkill) == null)
					sBuff.getEffects(player, pet);
			}
		}
	}
	
	/**
	 * Realistic auto-potions (CP / HP / MP) with stable per-phantom cooldown timestamps.
	 */
	public static void useAutoPotions(PhantomOld player)
	{
		final long now = System.currentTimeMillis();
		
		// CP Potion (5592)
		final double cpRatio = player.getCurrentCp() / Math.max(1.0, player.getMaxCp());
		if (cpRatio < 0.78 && now >= player.getLastCpPotion())
		{
			player.setLastCpPotion(now + humanDelay(900, 1400));
			player.setCurrentCp(Math.min(player.getMaxCp(), player.getCurrentCp() + 200));
			player.broadcastPacket(new MagicSkillUse(player, player, 2166, 1, 0, 0));
		}
		
		// Greater Healing Potion (1539)
		final double hpRatio = player.getCurrentHp() / Math.max(1.0, player.getMaxHp());
		if (hpRatio < 0.65 && now >= player.getLastHpPotion())
		{
			player.setLastHpPotion(now + humanDelay(4500, 6500));
			player.setCurrentHp(Math.min(player.getMaxHp(), player.getCurrentHp() + 435));
			player.broadcastPacket(new MagicSkillUse(player, player, 2037, 1, 0, 0));
		}
		
		// Mana Potion (728)
		final double mpRatio = player.getCurrentMp() / Math.max(1.0, player.getMaxMp());
		if (mpRatio < 0.35 && now >= player.getLastMpPotion())
		{
			player.setLastMpPotion(now + humanDelay(5000, 7500));
			player.setCurrentMp(Math.min(player.getMaxMp(), player.getCurrentMp() + 500));
			player.broadcastPacket(new MagicSkillUse(player, player, 2005, 1, 0, 0));
		}
	}
	
	/**
	 * Attempts tactical kiting away from close-range targets or nearby attackers, validated by GeoEngine.
	 * @return true if a kite move was triggered.
	 */
	public static boolean tryKiting(PhantomOld player, Creature target, Profile profile)
	{
		if (!Config.PHANTOM_KITING_ENABLED || !profile.isRanged())
			return false;
		
		final boolean isRobe = profile.archetype == Archetype.MAGE || profile.archetype == Archetype.SUPPORT;
		final int triggerDist = isRobe ? 280 : 240;
		final double triggerDistSq = triggerDist * (double) triggerDist;
		
		Creature threat = null;
		final Player lastAttacker = player.getLastAttacker();
		if (lastAttacker != null && lastAttacker.isOnline() && !lastAttacker.isDead() && (System.currentTimeMillis() - player.getLastAttackerTime() < 5000L))
		{
			if (player.getPlanDistanceSq(lastAttacker.getX(), lastAttacker.getY()) <= triggerDistSq)
				threat = lastAttacker;
		}
		if (threat == null && target != null && !target.isDead() && player.getPlanDistanceSq(target.getX(), target.getY()) <= triggerDistSq)
			threat = target;
		
		if (threat == null)
			return false;
		
		final double dx = player.getX() - threat.getX();
		final double dy = player.getY() - threat.getY();
		final double len = Math.max(1.0, Math.hypot(dx, dy));
		final int kiteDist = Rnd.get(260, 360);
		final int nx = player.getX() + (int) ((dx / len) * kiteDist) + Rnd.get(-60, 60);
		final int ny = player.getY() + (int) ((dy / len) * kiteDist) + Rnd.get(-60, 60);
		final int nz = player.getZ();
		
		if (GeoEngine.getInstance().canMoveToTarget(player.getX(), player.getY(), nz, nx, ny, nz))
		{
			player.setRunning();
			player.getAI().setIntention(CtrlIntention.MOVE_TO, new Location(nx, ny, nz));
			return true;
		}
		return false;
	}
	
	/**
	 * Checks anti-stuck progress. If stalled for 3 consecutive cycles, performs a lateral Geo-validated step.
	 */
	public static boolean checkAndRecoverStuck(PhantomOld player)
	{
		if (player.updateAndCheckStuck())
		{
			final int nx = player.getX() + Rnd.get(-180, 180);
			final int ny = player.getY() + Rnd.get(-180, 180);
			final int nz = player.getZ();
			player.setTarget(null);
			if (GeoEngine.getInstance().canMoveToTarget(player.getX(), player.getY(), nz, nx, ny, nz))
			{
				player.setRunning();
				player.getAI().setIntention(CtrlIntention.MOVE_TO, new Location(nx, ny, nz));
			}
			return true;
		}
		return false;
	}
	
	/**
	 * Executes one complete human-like combat tick for the phantom using its real Interlude ClassId skills,
	 * with safe fallback to basic attack / follow if useMagic cannot run.
	 * @return recommended delay in ms before next AI tick.
	 */
	public static int executeCombatTick(PhantomOld player, Creature target)
	{
		if (player == null || !player.isOnline() || player.isDead())
			return 0;
		
		final Profile profile = getProfile(player.getClassId());
		useAutoPotions(player);
		maintainSummonerPet(player, profile);
		
		if (target == null || target.isDead())
		{
			// Occasional human micro-pause after a kill
			return Rnd.get(100) < 35 ? humanDelay(1800, 4200) : humanDelay(450, 950);
		}
		
		if (player.isSpawnProtected())
			player.setSpawnProtection(false);
		
		// Face target
		player.setHeading(calculateHeading(player.getX(), player.getY(), target.getX(), target.getY()));
		
		// Anti-stuck check
		if (checkAndRecoverStuck(player))
			return humanDelay(900, 1400);
		
		// Kiting for ranged classes when target closes in
		if (tryKiting(player, target, profile))
			return humanDelay(650, 1050);
		
		// Summoner / Hell Knight directs pet to attack
		if ((profile.archetype == Archetype.SUMMONER || profile.classId == ClassId.HELL_KNIGHT) && player.getPet() != null && !player.getPet().isDead())
		{
			player.getPet().setTarget(target);
			player.getPet().getAI().setIntention(CtrlIntention.ATTACK, target);
		}
		
		// Ensure within preferred range + LoS
		if (!player.isInsideRadius(target.getX(), target.getY(), target.getZ(), profile.preferredRange, false, false) || !GeoEngine.getInstance().canSeeTarget(player, target))
		{
			player.setRunning();
			player.getAI().setIntention(CtrlIntention.FOLLOW, target);
			return humanDelay(850, 1350);
		}
		
		// Low HP / engage self-buffs
		final double hpRatio = player.getCurrentHp() / Math.max(1.0, player.getMaxHp());
		for (int buffId : profile.selfBuffSkills)
		{
			final L2Skill buff = player.getSkill(buffId);
			if (buff == null || player.isSkillDisabled(buff) || player.getFirstEffect(buffId) != null)
				continue;
			if (player.getCurrentMp() < buff.getMpConsume())
				continue;
			// Save Frenzy/Guts/Zealot/UE/Celestial/UD/Vengeance/ToL/Angelic Icon for low HP
			final boolean isEmergency = buffId == 176 || buffId == 139 || buffId == 420 || buffId == 111 || buffId == 1418 || buffId == 110 || buffId == 368 || buffId == 341 || buffId == 406;
			if (isEmergency && hpRatio > 0.45)
				continue;
			if (player.useMagic(buff, true, false))
				return humanDelay(650, 1100);
		}
		
		// Cardinal / Support prioritizes healing/buffing nearby allies before attacking
		if (trySupportNearbyAlly(player, profile))
			return humanDelay(750, 1150);
		
		// Cardinal heals self when HP < 55%
		if (profile.classId == ClassId.CARDINAL && hpRatio < 0.55)
		{
			final L2Skill heal = player.getSkill(1401);
			if (heal != null && !player.isSkillDisabled(heal) && player.getCurrentMp() >= heal.getMpConsume())
			{
				player.setTarget(player);
				if (player.useMagic(heal, true, false))
					return humanDelay(850, 1250);
			}
		}
		
		// Opener / debuff / CC if not yet active on target (max 1 attempt per 8s per target to prevent debuff spam)
		final double targetHpRatio = target.getCurrentHp() / Math.max(1.0, target.getMaxHp());
		final long now = System.currentTimeMillis();
		final boolean canAttemptOpener = target.getObjectId() != player.getLastOpenerTargetId() || (now - player.getLastOpenerTime() > 8000L);
		if (targetHpRatio > 0.25 && canAttemptOpener)
		{
			for (int openerId : profile.openerSkills)
			{
				final L2Skill opener = player.getSkill(openerId);
				if (opener == null || player.isSkillDisabled(opener) || target.getFirstEffect(openerId) != null)
					continue;
				if (player.getCurrentMp() < opener.getMpConsume())
					continue;
				player.setTarget(target);
				player.recordOpenerAttempt(target.getObjectId(), now);
				if (player.useMagic(opener, true, false))
					return humanDelay(750, 1200);
			}
		}
		
		// Primary damage skill rotation (skip expensive skills when target < 15% HP)
		if (targetHpRatio >= 0.15 || profile.archetype == Archetype.MAGE)
		{
			for (int dmgId : profile.damageSkills)
			{
				final L2Skill skill = player.getSkill(dmgId);
				if (skill == null || player.isSkillDisabled(skill))
					continue;
				if (player.getCurrentMp() < skill.getMpConsume())
					continue;
				player.setTarget(target);
				if (player.useMagic(skill, true, false))
					return humanDelay(580, 980);
			}
		}
		
		// Safe fallback: basic attack so the phantom never stalls when out of MP or on cooldown
		player.setTarget(target);
		player.getAI().setIntention(CtrlIntention.ATTACK, target);
		return humanDelay(650, 1100);
	}
	
	public static int calculateHeading(int x1, int y1, int x2, int y2)
	{
		double angleTarget = Math.toDegrees(Math.atan2(y2 - y1, x2 - x1));
		if (angleTarget < 0)
			angleTarget += 360;
		return (int) (angleTarget * 182.044444444);
	}
	
	/**
	 * Updates the thread-safe Anti-Zerg attacker counter when a phantom changes or clears its target.
	 */
	public static void assignTarget(PhantomOld phantom, Player newTarget)
	{
		if (phantom == null)
			return;
		final int newId = (newTarget != null && !newTarget.isDead()) ? newTarget.getObjectId() : 0;
		final int prevId = phantom.getTrackedTargetId();
		if (prevId == newId)
			return;
		if (prevId != 0)
			decrementAttackerCount(prevId);
		if (newId != 0)
			TARGET_ATTACKERS.computeIfAbsent(newId, k -> new AtomicInteger(0)).incrementAndGet();
		phantom.setTrackedTargetId(newId);
	}
	
	/**
	 * Releases this phantom's tracked target from the Anti-Zerg counter (safe to call multiple times).
	 */
	public static void releaseTarget(PhantomOld phantom)
	{
		if (phantom == null)
			return;
		final int prevId = phantom.getTrackedTargetId();
		if (prevId != 0)
		{
			decrementAttackerCount(prevId);
			phantom.setTrackedTargetId(0);
		}
	}
	
	private static void decrementAttackerCount(int targetId)
	{
		final AtomicInteger counter = TARGET_ATTACKERS.get(targetId);
		if (counter == null)
			return;
		if (counter.decrementAndGet() <= 0)
			TARGET_ATTACKERS.remove(targetId, counter);
	}
	
	public static int getAttackerCount(int targetId)
	{
		final AtomicInteger counter = TARGET_ATTACKERS.get(targetId);
		return counter != null ? Math.max(0, counter.get()) : 0;
	}
	
	/**
	 * Selects a target with balanced weights between real players and Phantoms,
	 * enforcing Anti-Zerg spread (penalizing targets already focused by 3+ Phantoms),
	 * LoS preference, invulnerability penalty, and random jitter to prevent synchronized tunnel vision.
	 */
	public static Player selectBalancedTarget(Player self, List<Player> candidates)
	{
		if (self == null || candidates == null || candidates.isEmpty())
			return null;
		
		final int px = self.getX();
		final int py = self.getY();
		final int currentTrackedId = (self instanceof PhantomOld) ? ((PhantomOld) self).getTrackedTargetId() : 0;
		
		Player best = null;
		double bestScore = Double.MAX_VALUE;
		
		for (Player candidate : candidates)
		{
			if (candidate == null)
				continue;
			final double dx = candidate.getX() - px;
			final double dy = candidate.getY() - py;
			final double dist = Math.hypot(dx, dy);
			if (dist >= 6000.0)
				continue;
			
			double score = dist;
			
			// Avoid invulnerable targets (Celestial/Medusa) when others exist
			if (candidate.isInvul())
				score += 5000.0;
			
			// Anti-Zerg penalty (exclude self if already counting toward this target)
			int attackers = getAttackerCount(candidate.getObjectId());
			if (currentTrackedId == candidate.getObjectId() && attackers > 0)
				attackers--;
			
			if (attackers >= Config.PHANTOM_MAX_ATTACKERS_PER_TARGET)
				score += 2200.0 + ((attackers - Config.PHANTOM_MAX_ATTACKERS_PER_TARGET) * 900.0);
			else
				score += attackers * 220.0;
			
			// Balanced jitter so multiple bots don't pick the exact same target in the same tick
			score += Rnd.get(0, 450);
			
			// Short-circuit: skip expensive GeoEngine raycast if score already cannot beat bestScore
			if (score >= bestScore)
				continue;
			
			// Line of sight preference
			if (dist > 1800.0 || !GeoEngine.getInstance().canSeeTarget(self, candidate))
				score += 1800.0;
			
			if (score < bestScore)
			{
				bestScore = score;
				best = candidate;
			}
		}
		return best;
	}
	
	/**
	 * Determines whether a phantom should periodically re-evaluate and switch targets.
	 */
	public static boolean shouldSwitchTarget(PhantomOld phantom, Player activeTarget)
	{
		if (phantom == null || activeTarget == null || !activeTarget.isOnline() || activeTarget.isDead())
			return true;
		if (activeTarget.isInvul() || activeTarget.isSpawnProtected())
			return true;
		
		final Profile profile = getProfile(phantom.getClassId());
		final int maxEngageRange = profile.preferredRange + 650;
		if (!phantom.isInsideRadius(activeTarget.getX(), activeTarget.getY(), activeTarget.getZ(), maxEngageRange, false, false))
			return true;
		
		final long now = System.currentTimeMillis();
		if (now >= phantom.getNextTargetSwitchTime())
		{
			phantom.setNextTargetSwitchTime(now + humanDelay(4000, 7000));
			if (!GeoEngine.getInstance().canSeeTarget(phantom, activeTarget))
				return true;
			if (Rnd.get(100) < Config.PHANTOM_TARGET_SWITCH_CHANCE)
				return true;
		}
		return false;
	}
	
	/**
	 * Checks whether two players are allies under the active context:
	 * - TvT / CTF: exclusively event team rule.
	 * - Castle Siege: same siege side (ATTACKER or DEFENDER/OWNER) or same Clan/Ally/Party.
	 * - Open PvP / Farm / RaidBoss: same L2Party, same ClanId or same AllyId.
	 */
	public static boolean isAlly(Player self, Player other)
	{
		if (self == null || other == null)
			return false;
		if (self == other)
			return true;
		
		// Closed team events
		if (self._inEventTvT && other._inEventTvT && TvT.is_started())
			return self._teamNameTvT != null && self._teamNameTvT.equals(other._teamNameTvT);
		if (self._inEventCTF && other._inEventCTF && CTF.is_started())
			return self._teamNameCTF != null && self._teamNameCTF.equals(other._teamNameCTF);
		
		// Same Party
		final L2Party selfParty = self.getParty();
		if (selfParty != null && selfParty == other.getParty())
			return true;
		
		// Same Clan or Ally
		if (self.getClanId() > 0 && self.getClanId() == other.getClanId())
			return true;
		if (self.getAllyId() > 0 && self.getAllyId() == other.getAllyId())
			return true;
		
		// Castle Siege same side
		final Siege siege = CastleManager.getInstance().getSiege(self);
		if (siege != null && siege.isInProgress() && self.getClan() != null && other.getClan() != null)
		{
			final boolean selfAttacker = siege.checkSide(self.getClan(), SiegeSide.ATTACKER);
			final boolean otherAttacker = siege.checkSide(other.getClan(), SiegeSide.ATTACKER);
			final boolean selfDefender = siege.checkSides(self.getClan(), SiegeSide.DEFENDER, SiegeSide.OWNER);
			final boolean otherDefender = siege.checkSides(other.getClan(), SiegeSide.DEFENDER, SiegeSide.OWNER);
			if ((selfAttacker && otherAttacker) || (selfDefender && otherDefender))
				return true;
		}
		
		return false;
	}
	
	/**
	 * Attempts to heal or buff a nearby ally (same Clan / Ally / Party / Siege side).
	 * Used by CARDINAL and DOMINATOR with priority over attacking gates/towers during Siege.
	 */
	public static boolean trySupportNearbyAlly(PhantomOld player, Profile profile)
	{
		if (player == null || profile.archetype != Archetype.SUPPORT || !player.isOnline() || player.isDead())
			return false;
		
		if (player.getClassId() == ClassId.CARDINAL)
		{
			final L2Skill heal = player.getSkill(1401); // Major Heal
			if (heal != null && !player.isSkillDisabled(heal) && player.getCurrentMp() >= heal.getMpConsume())
			{
				Player lowest = null;
				double lowestRatio = 0.65;
				for (Player ally : player.getKnownTypeInRadius(Player.class, 650))
				{
					if (ally == null || ally.isDead() || !isAlly(player, ally))
						continue;
					final double ratio = ally.getCurrentHp() / Math.max(1.0, ally.getMaxHp());
					if (ratio < lowestRatio && GeoEngine.getInstance().canSeeTarget(player, ally))
					{
						lowestRatio = ratio;
						lowest = ally;
					}
				}
				if (lowest != null)
				{
					player.setTarget(lowest);
					if (player.useMagic(heal, true, false))
						return true;
				}
			}
		}
		else if (player.getClassId() == ClassId.DOMINATOR)
		{
			final L2Skill cov = player.getSkill(1363); // Chant of Victory
			if (cov != null && !player.isSkillDisabled(cov) && player.getCurrentMp() >= cov.getMpConsume())
			{
				for (Player ally : player.getKnownTypeInRadius(Player.class, 400))
				{
					if (ally == null || ally.isDead() || !isAlly(player, ally))
						continue;
					if (ally.getFirstEffect(1363) == null)
					{
						if (player.useMagic(cov, true, false))
							return true;
					}
				}
			}
		}
		return false;
	}
	
	/**
	 * Utility to select a valid Player target prioritizing a recent, visible, non-invulnerable attacker.
	 */
	public static Player getPriorityAttacker(PhantomOld player)
	{
		final Player attacker = player.getLastAttacker();
		if (attacker != null && attacker.isOnline() && !attacker.isDead()
			&& !isAlly(player, attacker)
			&& !attacker.isInvul() && !attacker.isSpawnProtected()
			&& System.currentTimeMillis() - player.getLastAttackerTime() < 6000L
			&& player.isInsideRadius(attacker.getX(), attacker.getY(), attacker.getZ(), 1100, false, false)
			&& GeoEngine.getInstance().canSeeTarget(player, attacker))
			return attacker;
		
		// Clan / Ally / Party assist when enabled
		if (Config.PHANTOM_ASSIST_CLAN_ALLY)
		{
			for (Player ally : player.getKnownTypeInRadius(Player.class, 900))
			{
				if (ally == null || ally == player || ally.isDead() || !(ally instanceof PhantomOld) || !isAlly(player, ally))
					continue;
				final PhantomOld allyPhantom = (PhantomOld) ally;
				final Player allyAttacker = allyPhantom.getLastAttacker();
				if (allyAttacker != null && allyAttacker.isOnline() && !allyAttacker.isDead()
					&& !isAlly(player, allyAttacker)
					&& !allyAttacker.isInvul() && !allyAttacker.isSpawnProtected()
					&& System.currentTimeMillis() - allyPhantom.getLastAttackerTime() < 5000L
					&& getAttackerCount(allyAttacker.getObjectId()) < Config.PHANTOM_MAX_ATTACKERS_PER_TARGET
					&& GeoEngine.getInstance().canSeeTarget(player, allyAttacker))
					return allyAttacker;
			}
		}
		return null;
	}
}
