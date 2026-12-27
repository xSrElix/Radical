package phantom;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.LineNumberReader;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Logger;

import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.random.Rnd;

import com.l2jmega.Config;
import com.l2jmega.events.CTF;
import com.l2jmega.events.TvT;
import com.l2jmega.gameserver.data.CharTemplateTable;
import com.l2jmega.gameserver.data.ItemTable;
import com.l2jmega.gameserver.data.PlayerNameTable;
import com.l2jmega.gameserver.data.SkillTable;
import com.l2jmega.gameserver.data.sql.ClanTable;
import com.l2jmega.gameserver.geoengine.GeoEngine;
import com.l2jmega.gameserver.idfactory.IdFactory;
import com.l2jmega.gameserver.model.L2Augmentation;
import com.l2jmega.gameserver.model.L2Skill;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.WorldObject;
import com.l2jmega.gameserver.model.actor.Creature;
import com.l2jmega.gameserver.model.actor.ai.CtrlIntention;
import com.l2jmega.gameserver.model.actor.appearance.PcAppearance;
import com.l2jmega.gameserver.model.actor.instance.Monster;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.actor.template.PlayerTemplate;
import com.l2jmega.gameserver.model.base.ClassRace;
import com.l2jmega.gameserver.model.base.Experience;
import com.l2jmega.gameserver.model.base.Sex;
import com.l2jmega.gameserver.model.item.instance.ItemInstance;
import com.l2jmega.gameserver.model.location.Location;
import com.l2jmega.gameserver.network.L2GameClient;
import com.l2jmega.gameserver.network.L2GameClient.GameClientState;
import com.l2jmega.gameserver.network.serverpackets.MagicSkillUse;

public class Phantom_Farm
{
	
	static final Logger _log = Logger.getLogger(Phantom_Farm.class.getName());

	static int _setsCount = 0;
	static ArrayList<L2Set> _sets = new ArrayList<>();
	static Phantom_Farm _instance;
	static int _locsCount = 0;
	static ArrayList<Location> _PhantomsTownLoc = new ArrayList<>();
	
	public static Phantom_Farm getInstance()
	{
		return _instance;
	}
	
	private void load()
	{
			parceArmors();
			cacheFantoms();
			parceFarmLocs();
	}
	
	public void reload()
	{
		parceArmors();
		parceFarmLocs();
	}
	
	public static void init()
	{
		_instance = new Phantom_Farm();
		_instance.load();
	}
	
	private static void parceFarmLocs()
	{
		_PhantomsTownLoc.clear();
		final File localFile = new File("./config/custom/phantom/farm_locs.ini");
		if (!localFile.exists())
			return;
		
		try (LineNumberReader localLineNumberReader = new LineNumberReader(new BufferedReader(new FileReader(localFile))))
		{
			String str;
			while ((str = localLineNumberReader.readLine()) != null)
			{
				if ((str.trim().length() != 0) && (!str.startsWith("#")))
				{
					String[] arrayOfString = str.split(",");
					_PhantomsTownLoc.add(new Location(Integer.parseInt(arrayOfString[0]), Integer.parseInt(arrayOfString[1]), Integer.parseInt(arrayOfString[2])));
				}
			}
			_locsCount = Math.max(0, _PhantomsTownLoc.size() - 1);
		}
		catch (Exception localException2)
		{
			localException2.printStackTrace();
		}
	}
	
		
	static int getFaceEquipe()
	{
		return Config.LIST_PHANTOM_FACE.get(Rnd.get(Config.LIST_PHANTOM_FACE.size()));
	}
	
	static int getHairEquipe()
	{
		return Config.LIST_PHANTOM_HAIR.get(Rnd.get(Config.LIST_PHANTOM_HAIR.size()));
	}
	
	final static List<String> list_title = new ArrayList<>();
	
	
	static String getNameColor()
	{
		return Config.PHANTOM_PLAYERS_NAME_CLOLORS.get(Rnd.get(Config.PHANTOM_PLAYERS_NAME_CLOLORS.size()));
	}
	
	static String getTitleColor()
	{
		return Config.PHANTOM_PLAYERS_TITLE_CLOLORS.get(Rnd.get(Config.PHANTOM_PLAYERS_TITLE_CLOLORS.size()));
	}
	
	private static void parceArmors()
	{
		if (!_sets.isEmpty())
			_sets.clear();
		
		final File localFile = new File("./config/custom/phantom/mage_sets.ini");
		if (!localFile.exists())
			return;
		
		try (LineNumberReader localLineNumberReader = new LineNumberReader(new BufferedReader(new FileReader(localFile))))
		{
			String str;
			while ((str = localLineNumberReader.readLine()) != null)
			{
				if ((str.trim().length() != 0) && (!str.startsWith("#")))
				{
					String[] arrayOfString = str.split(",");
					_sets.add(new L2Set(Integer.parseInt(arrayOfString[0]), Integer.parseInt(arrayOfString[1]), Integer.parseInt(arrayOfString[2]), Integer.parseInt(arrayOfString[3]), Integer.parseInt(arrayOfString[4]), Integer.parseInt(arrayOfString[5]), Integer.parseInt(arrayOfString[6])));
				}
			}
			_setsCount = _sets.size();
		}
		catch (Exception localException2)
		{
			localException2.printStackTrace();
		}
	}
	
	private void cacheFantoms()
	{
		ThreadPool.schedule(new FantomTask(1), Rnd.get(5000, 15000));
	}
	
	static L2Set getRandomSet()
	{
		if (_sets.isEmpty())
			return null;
		return _sets.get(Rnd.get(_sets.size()));
	}
	
	static class L2Set
	{
		public int _body;
		public int _gaiters;
		public int _gloves;
		public int _boots;
		public int _weapon;
		public int _custom;
		public int _grade;
		
		L2Set(int paramInt1, int paramInt2, int paramInt3, int paramInt4, int paramInt5, int paramInt6, int paramInt7)
		{
			_body = paramInt1;
			_gaiters = paramInt2;
			_gloves = paramInt3;
			_boots = paramInt4;
			_weapon = paramInt5;
			_grade = paramInt6;
			_custom = paramInt7;
		}
	}
	
	public static ArrayList<Player> _add_phantom = new ArrayList<>();
	
	public static int getPhantomCount()
	{
		synchronized (_add_phantom)
		{
			return _add_phantom.size();
		}
	}
	
	public static void removePhantom(Player spec)
	{
		if (spec == null)
			return;
		synchronized (_add_phantom)
		{
			_add_phantom.remove(spec);
		}
	}
	
	static SimpleDateFormat sdf = new SimpleDateFormat("HH");
	
	public class FantomTask implements Runnable
	{
		public int _task;
		
		public FantomTask(int paramInt)
		{
			_task = paramInt;
		}
		
		@Override
		public void run()
		{
			WhileLoop1.spawnfarm1();
			WhileLoop2.spawnfarm2();
			WhileLoop3.spawnfarm3();
		}
	}
	
	static class WhileLoop1
	{
		public static void spawnfarm1()
		{
			spawnNext(Config.COUNT_FARM_ARCHMAGE);
		}
		
		private static void spawnNext(final int remaining)
		{
			if (remaining <= 0)
				return;
			spawnFarmArchmage();
			if (remaining > 1)
				ThreadPool.schedule(() -> spawnNext(remaining - 1), Rnd.get(2100, 5200));
		}
	}
	
	static class WhileLoop2
	{
		public static void spawnfarm2()
		{
			spawnNext(Config.COUNT_FARM_MYSTICMUSE);
		}
		
		private static void spawnNext(final int remaining)
		{
			if (remaining <= 0)
				return;
			spawnFarmMysticmuse();
			if (remaining > 1)
				ThreadPool.schedule(() -> spawnNext(remaining - 1), Rnd.get(2100, 5200));
		}
	}
	
	static class WhileLoop3
	{
		public static void spawnfarm3()
		{
			spawnNext(Config.COUNT_FARM_STORMSCREAM);
		}
		
		private static void spawnNext(final int remaining)
		{
			if (remaining <= 0)
				return;
			spawnFarmStormscream();
			if (remaining > 1)
				ThreadPool.schedule(() -> spawnNext(remaining - 1), Rnd.get(2100, 5200));
		}
	}
	
	public static PhantomOld createArchmagefarm()
	{
		int objectId = IdFactory.getInstance().getNextId();
		String accountName = "AutoPilot";
		String playerName = PhantomNameManager.INSTANCE.getRandomAvailableName();
		
		int[] classes =
		{
			94,117,92
		};
		
		int classId = classes[Rnd.get(classes.length)];
		
		final PlayerTemplate template = CharTemplateTable.getInstance().getTemplate(classId);
		PcAppearance app = getRandomAppearance(template.getRace());
		PhantomOld player = new PhantomOld(objectId, template, accountName, app);
		
		player.setName(playerName);
		player.setAccessLevel(Config.DEFAULT_ACCESS_LEVEL);
		PlayerNameTable.getInstance().addPlayer(objectId, accountName, playerName, player.getAccessLevel().getLevel());
		player.setBaseClass(player.getClassId());
		setLevel(player, 81);
		player.heal();
		
		return player;
	}
	
	public static PhantomOld createMysticmusefarm()
	{
		int objectId = IdFactory.getInstance().getNextId();
		String accountName = "AutoPilot";
		String playerName = PhantomNameManager.INSTANCE.getRandomAvailableName();
		
		int[] classes =
		{
			103,117,92
		};
		
		int classId = classes[Rnd.get(classes.length)];
		
		final PlayerTemplate template = CharTemplateTable.getInstance().getTemplate(classId);
		PcAppearance app = getRandomAppearance(template.getRace());
		PhantomOld player = new PhantomOld(objectId, template, accountName, app);
		
		player.setName(playerName);
		player.setAccessLevel(Config.DEFAULT_ACCESS_LEVEL);
		PlayerNameTable.getInstance().addPlayer(objectId, accountName, playerName, player.getAccessLevel().getLevel());
		player.setBaseClass(player.getClassId());
		setLevel(player, 81);
		player.heal();
		
		return player;
	}
	
	public static PhantomOld createStormscreamfarm()
	{
		int objectId = IdFactory.getInstance().getNextId();
		String accountName = "AutoPilot";
		String playerName = PhantomNameManager.INSTANCE.getRandomAvailableName();
		
		int[] classes =
		{
			110,117,92,115,94
		};
		
		int classId = classes[Rnd.get(classes.length)];
		
		final PlayerTemplate template = CharTemplateTable.getInstance().getTemplate(classId);
		PcAppearance app = getRandomAppearance(template.getRace());
		PhantomOld player = new PhantomOld(objectId, template, accountName, app);
		
		player.setName(playerName);
		player.setAccessLevel(Config.DEFAULT_ACCESS_LEVEL);
		PlayerNameTable.getInstance().addPlayer(objectId, accountName, playerName, player.getAccessLevel().getLevel());
		player.setBaseClass(player.getClassId());
		setLevel(player, 81);
		player.heal();
		
		return player;
	}
	
	public static PcAppearance getRandomAppearance(ClassRace race)
	{
		
		Sex randomSex = Rnd.get(1, 2) == 1 ? Sex.MALE : Sex.FEMALE;
		int hairStyle = Rnd.get(0, randomSex == Sex.MALE ? 4 : 6);
		int hairColor = Rnd.get(0, 3);
		int faceId = Rnd.get(0, 2);
		
		return new PcAppearance((byte) faceId, (byte) hairColor, (byte) hairStyle, randomSex);
	}
	
	public static void setLevel(PhantomOld player, int level)
	{
		if (level >= 1 && level <= Experience.MAX_LEVEL)
		{
			long pXp = player.getExp();
			long tXp = Experience.LEVEL[81];
			
			if (pXp > tXp)
				player.removeExpAndSp(pXp - tXp, 0);
			else if (pXp < tXp)
				player.addExpAndSp(tXp - pXp, 0);
		}
	}
	
	public static PhantomOld spawnFarmArchmage()
	{
		L2GameClient client = new L2GameClient(null);
		client.setDetached(true);
		
		PhantomOld activeChar = createArchmagefarm();
		activeChar.setClient(client);
		client.setActiveChar(activeChar);
		activeChar.setOnlineStatus(true, false);
		client.setState(GameClientState.IN_GAME);
		client.setAccountName(activeChar.getAccountName());
		World.getInstance().addPlayer(activeChar);
		activeChar.setIsPhantom(true);
		activeChar.setIsFarmArchMage(true);
		L2Set localL2Set = getRandomSet();
		if (localL2Set == null)
			return null;
		ItemInstance localL2ItemInstance1 = ItemTable.getInstance().createDummyItem(localL2Set._body);
		ItemInstance localL2ItemInstance2 = ItemTable.getInstance().createDummyItem(localL2Set._gaiters);
		ItemInstance localL2ItemInstance3 = ItemTable.getInstance().createDummyItem(localL2Set._gloves);
		ItemInstance localL2ItemInstance4 = ItemTable.getInstance().createDummyItem(localL2Set._boots);
		ItemInstance localL2ItemInstance5 = ItemTable.getInstance().createDummyItem(localL2Set._weapon);
		ItemInstance localL2ItemInstance6 = null;
		
		ItemInstance WINGS = ItemTable.getInstance().createDummyItem(getFaceEquipe());
		ItemInstance HAIR = ItemTable.getInstance().createDummyItem(getHairEquipe());
		
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance1);
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance2);
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance3);
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance4);
		
		if (Config.ALLOW_PHANTOM_FACE)
			activeChar.getInventory().equipItemAndRecord(WINGS);
		
		if (Config.ALLOW_PHANTOM_HAIR)
			activeChar.getInventory().equipItemAndRecord(HAIR);
		
		if (localL2Set._custom > 0)
		{
			localL2ItemInstance6 = ItemTable.getInstance().createDummyItem(localL2Set._custom);
			activeChar.getInventory().equipItemAndRecord(localL2ItemInstance6);
		}
		activeChar.addSkill(SkillTable.getInstance().getInfo(9901, 1), true);
		
		startAttack(activeChar);
		
		Location localLocation = getRandomLoc();
		if (localLocation == null)
			return null;
		activeChar.spawnMe(localLocation.getX() + Rnd.get(-80, 80), localLocation.getY() + Rnd.get(-80, 80), localLocation.getZ());
		
		activeChar.setLastCords(activeChar.getX(), activeChar.getY(), activeChar.getZ());
		
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance5);
		
		if (Rnd.get(100) < 30 && Config.PHANTOM_PLAYERS_ARGUMENT_ANIM)
		{
			localL2ItemInstance5.setAugmentation(new L2Augmentation(1067847165, 3250, 1));
		}
		
		localL2ItemInstance5.setEnchantLevel(Rnd.get(Config.PHANTOM_PLAYERS_ENCHANT_MIN, Config.PHANTOM_PLAYERS_ENCHANT_MAX));
		
		if (Config.PLAYER_SPAWN_PROTECTION > 0)
			activeChar.setSpawnProtection(true);
		
		 if (Rnd.get(100) < Config.PHANTOM_PLAYERS_CREST_ATK && Config.ALLOW_PHANTOM_CREST_ATK)
		 {
		 activeChar.setClan(ClanTable.getInstance().getClan(getRandomClan()));
		 activeChar.getAppearance().setNameColor(Integer.decode("0x" + getNameColor()));
		 activeChar.getAppearance().setTitleColor(Integer.decode("0x" + getTitleColor()));
		 }
		 else
		 {
		activeChar.getAppearance().setNameColor(Integer.decode("0x" + Config.NAME_COLOR));
		activeChar.getAppearance().setTitleColor(Integer.decode("0x" + Config.TITLE_COLOR));
		 }
		
			String playerTitle = PhantomTitleManager.INSTANCE.getRandomAvailableTitle();
			
		if (Config.PHANTOM_TITLE_PHANTOM_ATK)
		{
			if(Config.PHANTOM_TITLE_CONFIG)
				activeChar.setTitle(getFixTitle());
			else if (Rnd.get(100) < Config.PHANTOM_CHANCE_TITLE)
				activeChar.setTitle(playerTitle);
		}
		
		activeChar.addSkill(SkillTable.getInstance().getInfo(9901, 1), true);
		
		if (Rnd.get(100) < Config.PHANTOM_CHANCE_MALARIA)
		{
			L2Skill skill = SkillTable.getInstance().getInfo(4554, 4);
			if (skill != null)
				skill.getEffects(activeChar, activeChar);
		}
		
		Disconect(activeChar);
		
		activeChar.onPlayerEnter();
		
		activeChar.heal();

		return activeChar;
	}
	
	public static PhantomOld spawnFarmMysticmuse()
	{
		L2GameClient client = new L2GameClient(null);
		client.setDetached(true);
		
		PhantomOld activeChar = createMysticmusefarm();
		activeChar.setClient(client);
		client.setActiveChar(activeChar);
		activeChar.setOnlineStatus(true, false);
		client.setState(GameClientState.IN_GAME);
		client.setAccountName(activeChar.getAccountName());
		World.getInstance().addPlayer(activeChar);
		activeChar.setIsPhantom(true);
		activeChar.setIsFarmMysticMuse(true);
		L2Set localL2Set = getRandomSet();
		if (localL2Set == null)
			return null;
		ItemInstance localL2ItemInstance1 = ItemTable.getInstance().createDummyItem(localL2Set._body);
		ItemInstance localL2ItemInstance2 = ItemTable.getInstance().createDummyItem(localL2Set._gaiters);
		ItemInstance localL2ItemInstance3 = ItemTable.getInstance().createDummyItem(localL2Set._gloves);
		ItemInstance localL2ItemInstance4 = ItemTable.getInstance().createDummyItem(localL2Set._boots);
		ItemInstance localL2ItemInstance5 = ItemTable.getInstance().createDummyItem(localL2Set._weapon);
		ItemInstance localL2ItemInstance6 = null;
		
		ItemInstance WINGS = ItemTable.getInstance().createDummyItem(getFaceEquipe());
		ItemInstance HAIR = ItemTable.getInstance().createDummyItem(getHairEquipe());
		
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance1);
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance2);
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance3);
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance4);
		
		if (Config.ALLOW_PHANTOM_FACE)
			activeChar.getInventory().equipItemAndRecord(WINGS);
		
		if (Config.ALLOW_PHANTOM_HAIR)
			activeChar.getInventory().equipItemAndRecord(HAIR);
		
		if (localL2Set._custom > 0)
		{
			localL2ItemInstance6 = ItemTable.getInstance().createDummyItem(localL2Set._custom);
			activeChar.getInventory().equipItemAndRecord(localL2ItemInstance6);
		}
		activeChar.addSkill(SkillTable.getInstance().getInfo(9901, 1), true);
		
		startAttack(activeChar);
		
		Location localLocation = getRandomLoc();
		if (localLocation == null)
			return null;
		activeChar.spawnMe(localLocation.getX() + Rnd.get(-80, 80), localLocation.getY() + Rnd.get(-80, 80), localLocation.getZ());
		
		activeChar.setLastCords(activeChar.getX(), activeChar.getY(), activeChar.getZ());
		
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance5);
		
		if (Rnd.get(100) < 30 && Config.PHANTOM_PLAYERS_ARGUMENT_ANIM)
		{
			localL2ItemInstance5.setAugmentation(new L2Augmentation(1067847165, 3250, 1));
		}
		
		localL2ItemInstance5.setEnchantLevel(Rnd.get(Config.PHANTOM_PLAYERS_ENCHANT_MIN, Config.PHANTOM_PLAYERS_ENCHANT_MAX));
		
		if (Config.PLAYER_SPAWN_PROTECTION > 0)
			activeChar.setSpawnProtection(true);
		
		 if (Rnd.get(100) < Config.PHANTOM_PLAYERS_CREST_ATK && Config.ALLOW_PHANTOM_CREST_ATK)
		 {
		 activeChar.setClan(ClanTable.getInstance().getClan(getRandomClan()));
		 activeChar.getAppearance().setNameColor(Integer.decode("0x" + getNameColor()));
		 activeChar.getAppearance().setTitleColor(Integer.decode("0x" + getTitleColor()));
		 }
		 else
		 {
		activeChar.getAppearance().setNameColor(Integer.decode("0x" + Config.NAME_COLOR));
		activeChar.getAppearance().setTitleColor(Integer.decode("0x" + Config.TITLE_COLOR));
		 }
		
			String playerTitle = PhantomTitleManager.INSTANCE.getRandomAvailableTitle();
			
		if (Config.PHANTOM_TITLE_PHANTOM_ATK)
		{
			if(Config.PHANTOM_TITLE_CONFIG)
				activeChar.setTitle(getFixTitle());
			else if (Rnd.get(100) < Config.PHANTOM_CHANCE_TITLE)
				activeChar.setTitle(playerTitle);
		}
		
		activeChar.addSkill(SkillTable.getInstance().getInfo(9901, 1), true);
		
		if (Rnd.get(100) < Config.PHANTOM_CHANCE_MALARIA)
		{
			L2Skill skill = SkillTable.getInstance().getInfo(4554, 4);
			if (skill != null)
				skill.getEffects(activeChar, activeChar);
		}
		
		Disconect(activeChar);
		
		activeChar.onPlayerEnter();
		
		activeChar.heal();

		return activeChar;
	}
	
	public static PhantomOld spawnFarmStormscream()
	{
		L2GameClient client = new L2GameClient(null);
		client.setDetached(true);
		
		PhantomOld activeChar = createStormscreamfarm();
		activeChar.setClient(client);
		client.setActiveChar(activeChar);
		activeChar.setOnlineStatus(true, false);
		client.setState(GameClientState.IN_GAME);
		client.setAccountName(activeChar.getAccountName());
		World.getInstance().addPlayer(activeChar);
		activeChar.setIsPhantom(true);
		activeChar.setIsFarmStormScream(true);
		L2Set localL2Set = getRandomSet();
		if (localL2Set == null)
			return null;
		ItemInstance localL2ItemInstance1 = ItemTable.getInstance().createDummyItem(localL2Set._body);
		ItemInstance localL2ItemInstance2 = ItemTable.getInstance().createDummyItem(localL2Set._gaiters);
		ItemInstance localL2ItemInstance3 = ItemTable.getInstance().createDummyItem(localL2Set._gloves);
		ItemInstance localL2ItemInstance4 = ItemTable.getInstance().createDummyItem(localL2Set._boots);
		ItemInstance localL2ItemInstance5 = ItemTable.getInstance().createDummyItem(localL2Set._weapon);
		ItemInstance localL2ItemInstance6 = null;
		
		ItemInstance WINGS = ItemTable.getInstance().createDummyItem(getFaceEquipe());
		ItemInstance HAIR = ItemTable.getInstance().createDummyItem(getHairEquipe());
		
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance1);
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance2);
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance3);
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance4);
		
		if (Config.ALLOW_PHANTOM_FACE)
			activeChar.getInventory().equipItemAndRecord(WINGS);
		
		if (Config.ALLOW_PHANTOM_HAIR)
			activeChar.getInventory().equipItemAndRecord(HAIR);
		
		if (localL2Set._custom > 0)
		{
			localL2ItemInstance6 = ItemTable.getInstance().createDummyItem(localL2Set._custom);
			activeChar.getInventory().equipItemAndRecord(localL2ItemInstance6);
		}
		activeChar.addSkill(SkillTable.getInstance().getInfo(9901, 1), true);
		
		startAttack(activeChar);
		
		Location localLocation = getRandomLoc();
		if (localLocation == null)
			return null;
		activeChar.spawnMe(localLocation.getX() + Rnd.get(-80, 80), localLocation.getY() + Rnd.get(-80, 80), localLocation.getZ());
		
		activeChar.setLastCords(activeChar.getX(), activeChar.getY(), activeChar.getZ());
		
		activeChar.getInventory().equipItemAndRecord(localL2ItemInstance5);
		
		if (Rnd.get(100) < 30 && Config.PHANTOM_PLAYERS_ARGUMENT_ANIM)
		{
			localL2ItemInstance5.setAugmentation(new L2Augmentation(1067847165, 3250, 1));
		}
		
		localL2ItemInstance5.setEnchantLevel(Rnd.get(Config.PHANTOM_PLAYERS_ENCHANT_MIN, Config.PHANTOM_PLAYERS_ENCHANT_MAX));
		
		if (Config.PLAYER_SPAWN_PROTECTION > 0)
			activeChar.setSpawnProtection(true);
		
		 if (Rnd.get(100) < Config.PHANTOM_PLAYERS_CREST_ATK && Config.ALLOW_PHANTOM_CREST_ATK)
		 {
		 activeChar.setClan(ClanTable.getInstance().getClan(getRandomClan()));
		 activeChar.getAppearance().setNameColor(Integer.decode("0x" + getNameColor()));
		 activeChar.getAppearance().setTitleColor(Integer.decode("0x" + getTitleColor()));
		 }
		 else
		 {
		activeChar.getAppearance().setNameColor(Integer.decode("0x" + Config.NAME_COLOR));
		activeChar.getAppearance().setTitleColor(Integer.decode("0x" + Config.TITLE_COLOR));
		 }
		
			String playerTitle = PhantomTitleManager.INSTANCE.getRandomAvailableTitle();
			
		if (Config.PHANTOM_TITLE_PHANTOM_ATK)
		{
			if(Config.PHANTOM_TITLE_CONFIG)
				activeChar.setTitle(getFixTitle());
			else if (Rnd.get(100) < Config.PHANTOM_CHANCE_TITLE)
				activeChar.setTitle(playerTitle);
		}
		
		activeChar.addSkill(SkillTable.getInstance().getInfo(9901, 1), true);
		
		if (Rnd.get(100) < Config.PHANTOM_CHANCE_MALARIA)
		{
			L2Skill skill = SkillTable.getInstance().getInfo(4554, 4);
			if (skill != null)
				skill.getEffects(activeChar, activeChar);
		}
		
		Disconect(activeChar);
		
		activeChar.onPlayerEnter();
		
		activeChar.heal();

		return activeChar;
	}
	

	
	private static void scheduleNext(final Player player, final Runnable task, final long delayMs)
	{
		if (player == null || !player.isOnline())
			return;
		if (player instanceof PhantomOld)
			((PhantomOld) player).scheduleAiTask(task, delayMs);
		else
			ThreadPool.schedule(task, delayMs);
	}
	
	public static boolean doCastlist(final Player player)
	{
		if (player == null || !player.isOnline() || player.isDead())
			return false;
		
		final int px = player.getX();
		final int py = player.getY();
		Monster bestVisible = null;
		double bestVisibleDistSq = 6000.0 * 6000.0;
		Monster bestAny = null;
		double bestAnyDistSq = 6000.0 * 6000.0;
		
		for (Monster mob : player.getKnownType(Monster.class))
		{
			if (mob == null || mob.isDead())
				continue;
			final double dx = mob.getX() - px;
			final double dy = mob.getY() - py;
			final double distSq = dx * dx + dy * dy;
			if (distSq >= bestAnyDistSq)
				continue;
			
			if (distSq < bestVisibleDistSq && GeoEngine.getInstance().canSeeTarget(player, mob))
			{
				bestVisibleDistSq = distSq;
				bestVisible = mob;
			}
			bestAnyDistSq = distSq;
			bestAny = mob;
		}
		
		final Monster target = bestVisible != null ? bestVisible : bestAny;
		if (target == null)
		{
			player.stopMove(null);
			player.setTarget(null);
			player.getAI().setIntention(CtrlIntention.FOLLOW, null);
			
			if (Rnd.get(100) < 90)
			{
				player.rndWalkMonster();
				scheduleNext(player, () -> doCastlist(player), 2000);
			}
			else
				scheduleNext(player, () -> doCastlist(player), 1000);
			
			return false;
		}
		
		player.setTarget(target);
		player.setRunning();
		scheduleNext(player, () -> doCast(player, target), 1000);
		return true;
	}
	
	static void Seguir(final Player player, final Monster target)
	{
		if (player == null || !player.isOnline() || player.isDead() || player.isAttackP())
			return;
		
		if (target != null && !target.isDead())
			player.getAI().setIntention(CtrlIntention.FOLLOW, target);
		
		scheduleNext(player, () -> doCastlist(player), 1200);
	}
	
	static void doCast(final Player player, final Monster target)
	{
		if (player == null || !player.isOnline() || player.isDead())
			return;
		
		if (target == null || target.isDead() || player.getTarget() == null || (target._inEventTvT && TvT.is_started()) || (target._inEventCTF && CTF.is_started()))
		{
			player.stopMove(null);
			player.setTarget(null);
			scheduleNext(player, () -> doCastlist(player), 500);
			return;
		}
		
		if ((player.getZ() > (target.getZ() + 100)) || !GeoEngine.getInstance().canSeeTarget(player, target))
		{
			Seguir(player, target);
			return;
		}
		
		if (player.isFarmArchMage())
		{
			final int delay = Mage_Surrender(player, target, 1083, 17, Config.PHANTOM_SURRENDER_INTERVAL, 25);
			scheduleNext(player, () -> Archmage_Attack_Target(player, target), Math.max(100, delay));
		}
		else if (player.isFarmMysticMuse())
		{
			final int delay = Mage_Surrender(player, target, 1071, 14, Config.PHANTOM_SURRENDER_INTERVAL, 25);
			scheduleNext(player, () -> Mysticmuse_Attack_Target(player, target), Math.max(100, delay));
		}
		else if (player.isFarmStormScream())
		{
			final int delay = Mage_Surrender(player, target, 1074, 14, Config.PHANTOM_SURRENDER_INTERVAL, 25);
			scheduleNext(player, () -> Stormscream_Attack_Target(player, target), Math.max(100, delay));
		}
	}
	
	static int Mage_Surrender(Player player, Monster target, int skill_id, int skill_level, int delay, int random)
	{
		if (player.isSpawnProtected())
			player.setSpawnProtection(false);
		
		if (!player.isAllSkillsDisabled() && !player.isDead() && target != null && !target.isDead())
		{
			if (!checkRange(player, target))
				return 1200;
			
			if (player.isInsideRadius(target.getX(), target.getY(), target.getZ(), Config.PHANTOM_MAGE_RANGE, false, false) && GeoEngine.getInstance().canSeeTarget(player, target))
			{
				if (!target.isInvul())
				{
					L2Skill skill = SkillTable.getInstance().getInfo(skill_id, skill_level);
					if (skill != null)
						skill.getEffects(target, target);
				}
				player.stopMove(null);
				player.broadcastPacket(new MagicSkillUse(player, target, skill_id, skill_level, 500, 0, false));
				player.broadcastPacket(new MagicSkillUse(player, player, 2154, 1, 0, 0));
				player.getActingPlayer().getAI().clientStartAutoAttack();
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				return delay;
			}
		}
		return 0;
	}
	
	static int Archmage_Attack(Player player, Monster target, int skill_id, int skill_level, int delay)
	{
		if (player.isSpawnProtected())
			player.setSpawnProtection(false);
		
		if (!player.isAllSkillsDisabled() && !player.isDead() && target != null && !target.isDead())
		{
			if (!checkRange(player, target))
				return 1200;
			
			if (player.isInsideRadius(target.getX(), target.getY(), target.getZ(), Config.PHANTOM_MAGE_RANGE, false, false) && GeoEngine.getInstance().canSeeTarget(player, target))
			{
				player.stopMove(null);
				player.broadcastPacket(new MagicSkillUse(player, target, skill_id, skill_level, Config.PHANTOM_ARCHMAGE_EFFECT, 0, false));
				player.broadcastPacket(new MagicSkillUse(player, player, 2154, 1, 0, 0));
				player.getActingPlayer().getAI().clientStartAutoAttack();
				
				double mDef = target.getMDef(player, null);
				double damage = 91 * Math.sqrt(Config.POWER_PHANTOM) / mDef * 1000;
				
				if (Rnd.get(100) < Config.PHANTOM_ARCHMAGE_PERCENTAGE)
					target.reduceCurrentHp(damage, player, null);
				else
					target.reduceCurrentHp(damage / 2, player, null);
				
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				return delay;
			}
		}
		return 500;
	}
	
	static void Archmage_Attack_Target(Player player, Monster target)
	{
		if (player == null || !player.isOnline() || player.isDead() || player.isAttackP())
			return;
		
		if (target == null || target.isDead() || player.getTarget() == null || (target._inEventTvT && TvT.is_started()) || (target._inEventCTF && CTF.is_started()))
		{
			player.stopMove(null);
			player.setTarget(null);
			if (Rnd.get(100) < 60)
			{
				player.rndWalkMonster();
				scheduleNext(player, () -> doCastlist(player), 2500);
			}
			else
				scheduleNext(player, () -> doCastlist(player), 500);
			return;
		}
		
		if (GeoEngine.getInstance().canSeeTarget(player, target))
		{
			final int delay = Archmage_Attack(player, target, 1230, 1, Config.PHANTOM_ARCHMAGE_DANO_INTERVAL);
			scheduleNext(player, () -> Archmage_Attack_Target(player, target), Math.max(100, delay));
		}
		else
			Seguir(player, target);
	}
	
	static int Mysticmuse_Attack(Player player, Monster target, int skill_id, int skill_level, int delay)
	{
		if (player.isSpawnProtected())
			player.setSpawnProtection(false);
		
		if (!player.isDead() && !player.isAllSkillsDisabled() && !player.isAttackP() && target != null && !target.isDead())
		{
			if (!checkRange(player, target))
				return 1200;
			
			if (!player.isDead() && player.isInsideRadius(target.getX(), target.getY(), target.getZ(), Config.PHANTOM_MAGE_RANGE, false, false) && GeoEngine.getInstance().canSeeTarget(player, target) && !(target._inEventTvT && (TvT.is_started() || TvT.is_teleport())) && !(target._inEventCTF && (CTF.is_started() || CTF.is_teleport())))
			{
				player.stopMove(null);
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				player.broadcastPacket(new MagicSkillUse(player, target, skill_id, skill_level, Config.PHANTOM_SPELLSINGER_EFFECT, 0, false));
				player.getActingPlayer().getAI().clientStartAutoAttack();
				
				double mDef = target.getMDef(player, null);
				double damage = 91 * Math.sqrt(Config.POWER_PHANTOM) / mDef * 1000;
				
				if (Rnd.get(100) < Config.PHANTOM_SPELLSINGER_PERCENTAGE)
					target.reduceCurrentHp(damage, player, null);
				else
					target.reduceCurrentHp(damage / 2, player, null);
				
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				return delay;
			}
		}
		return 500;
	}
	
	static void Mysticmuse_Attack_Target(Player player, Monster target)
	{
		if (player == null || !player.isOnline() || player.isDead() || player.isAttackP())
			return;
		
		if (target == null || target.isDead() || player.getTarget() == null || (target._inEventTvT && TvT.is_started()) || (target._inEventCTF && CTF.is_started()))
		{
			player.stopMove(null);
			player.setTarget(null);
			if (Rnd.get(100) < 60)
			{
				player.rndWalkMonster();
				scheduleNext(player, () -> doCastlist(player), 2500);
			}
			else
				scheduleNext(player, () -> doCastlist(player), 500);
			return;
		}
		
		if (GeoEngine.getInstance().canSeeTarget(player, target))
		{
			final int delay = Mysticmuse_Attack(player, target, 1235, 1, Config.PHANTOM_SPELLSINGER_DANO_INTERVAL);
			scheduleNext(player, () -> Mysticmuse_Attack_Target(player, target), Math.max(100, delay));
		}
		else
			Seguir(player, target);
	}
	
	static int Stormscream_Attack(Player player, Monster target, int skill_id, int skill_level, int delay)
	{
		if (player.isSpawnProtected())
			player.setSpawnProtection(false);
		
		if (!player.isDead() && !player.isAllSkillsDisabled() && !player.isAttackP() && target != null && !target.isDead())
		{
			if (!checkRange(player, target))
				return 1200;
			
			if (!player.isDead() && player.isInsideRadius(target.getX(), target.getY(), target.getZ(), Config.PHANTOM_MAGE_RANGE, false, false) && GeoEngine.getInstance().canSeeTarget(player, target) && !(target._inEventTvT && (TvT.is_started() || TvT.is_teleport())) && !(target._inEventCTF && (CTF.is_started() || CTF.is_teleport())))
			{
				player.stopMove(null);
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				player.broadcastPacket(new MagicSkillUse(player, target, skill_id, skill_level, Config.PHANTOM_SPELLHOLLER_EFFECT, 0, false));
				if (Config.ALLOW_PHANTOM_PLAYERS_EFFECT_SHOT)
					player.broadcastPacket(new MagicSkillUse(player, player, 2164, 1, 0, 0));
				player.getActingPlayer().getAI().clientStartAutoAttack();
				
				double mDef = target.getMDef(player, null);
				double damage = 91 * Math.sqrt(Config.POWER_PHANTOM) / mDef * 1000;
				
				if (Rnd.get(100) < Config.PHANTOM_SPELLHOLLER_PERCENTAGE)
					target.reduceCurrentHp(damage, player, null);
				else
					target.reduceCurrentHp(damage / 2, player, null);
				
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				return delay;
			}
		}
		return 500;
	}
	
	static void Stormscream_Attack_Target(Player player, Monster target)
	{
		if (player == null || !player.isOnline() || player.isDead() || player.isAttackP())
			return;
		
		if (target == null || target.isDead() || player.getTarget() == null || (target._inEventTvT && TvT.is_started()) || (target._inEventCTF && CTF.is_started()))
		{
			player.stopMove(null);
			player.setTarget(null);
			if (Rnd.get(100) < 60)
			{
				player.rndWalkMonster();
				scheduleNext(player, () -> doCastlist(player), 2500);
			}
			else
				scheduleNext(player, () -> doCastlist(player), 500);
			return;
		}
		
		if (GeoEngine.getInstance().canSeeTarget(player, target))
		{
			final int delay = Stormscream_Attack(player, target, 1239, 1, Config.PHANTOM_SPELLHOLLER_DANO_INTERVAL);
			scheduleNext(player, () -> Stormscream_Attack_Target(player, target), Math.max(100, delay));
		}
		else
			Seguir(player, target);
	}
	
	static boolean checkRange(Player player, Monster target)
	{
		if (player.isDead() || target == null)
			return false;
		
		if (!player.isInsideRadius(target.getX(), target.getY(), target.getZ(), Config.PHANTOM_MAGE_RANGE, false, false) && !player.isMovementDisabled())
		{
			player.abortCast();
			player.getAI().setIntention(CtrlIntention.FOLLOW, target);
			return false;
		}
		return true;
	}
	
	public static int getRandomClan()
	{
		return Config.LIST_CLAN_ID.get(Rnd.get(Config.LIST_CLAN_ID.size()));
	}
	
	static String getFixTitle()
	{
		return Config.PHANTOM_TITLE.get(Rnd.get(Config.PHANTOM_TITLE.size()));
	}
	
	public static void Disconect(Player paramPlayer)
	{
		ThreadPool.schedule(new PhantomDelete(paramPlayer), Config.FARM_DISCONNETC_DELAY*1000);
	}
	
	static class PhantomDelete implements Runnable
	{
		Player _phantom;
		
		public PhantomDelete(Player paramPlayer)
		{
			_phantom = paramPlayer;
		}
		
		@Override
		public void run()
		{
			if (_phantom == null)
				return;
			if (_phantom.isFarmArchMage() || _phantom.isFarmMysticMuse() || _phantom.isFarmStormScream())
			{
				removePhantom(_phantom);
				PhantomOld fakePlayer = (PhantomOld) _phantom;
				fakePlayer.despawnPlayer();
			}
		}
	}
	public static void startAttack(Player paramPlayer)
	{
		scheduleNext(paramPlayer, new PhantomAtack(paramPlayer), Rnd.get(2100, 5200));
	}
	
	static class PhantomAtack implements Runnable
	{
		Player _phantom;
		
		public PhantomAtack(Player paramPlayer)
		{
			_phantom = paramPlayer;
		}
		
		@Override
		public void run()
		{
			if (_phantom == null || !_phantom.isOnline())
				return;
			if (!_phantom.isDead())
				doCastlist(_phantom);
		}
	}
	
	public static Location getRandomLoc()
	{
		if (_PhantomsTownLoc.isEmpty())
			return null;
		return _PhantomsTownLoc.get(Rnd.get(0, _PhantomsTownLoc.size() - 1));
	}
}
