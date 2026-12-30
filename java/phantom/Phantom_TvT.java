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

public class Phantom_TvT
{
	
	static final Logger _log = Logger.getLogger(Phantom_TvT.class.getName());
	static int _setsCount = 0;
	static ArrayList<L2Set> _sets = new ArrayList<>();
	static Phantom_TvT _instance;
	static int _locsCount = 0;
	static ArrayList<Location> _PhantomsTownLoc = new ArrayList<>();
	
	public static Phantom_TvT getInstance()
	{
		return _instance;
	}
	
	private void load()
	{
		parceArmors();
		cacheFantoms();
		parceTownLocs();

	}
	
	private static void parceTownLocs()
	{
		_PhantomsTownLoc.clear();
		final File localFile = new File("./config/custom/phantom/tvt_event_locs.ini");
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
	
	public void reload()
	{
		parceArmors();
	}
	
	public static void init()
	{
		_instance = new Phantom_TvT();
		_instance.load();
	}
	
	static int getFaceEquipe()
	{
		return Config.LIST_PHANTOM_FACE.get(Rnd.get(Config.LIST_PHANTOM_FACE.size()));
	}
	
	static int getHairEquipe()
	{
		return Config.LIST_PHANTOM_HAIR.get(Rnd.get(Config.LIST_PHANTOM_HAIR.size()));
	}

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
		ThreadPool.schedule(new FantomTask(1), Rnd.get(3000, 13000));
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
	
	static class L2Fantome
	{
		public String name;
		public String title;
		public int x;
		public int y;
		public int z;
		
		L2Fantome(String paramString1, String paramString2, int paramInt1, int paramInt2, int paramInt3, int paramInt4)
		{
			this.name = paramString1;
			this.title = paramString2;
			this.x = paramInt1;
			this.y = paramInt2;
			this.z = paramInt3;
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
			WhileLoop1.spawnTvT1();
			WhileLoop2.spawnTvT2();
			WhileLoop3.spawnTvT3();
		}
	}
	
	static class WhileLoop1
	{
		public static void spawnTvT1()
		{
			spawnNext(Config.COUNT_TVT_ARCHMAGE);
		}
		
		private static void spawnNext(final int remaining)
		{
			if (remaining <= 0)
				return;
			spawnTvTArchmage();
			if (remaining > 1)
				ThreadPool.schedule(() -> spawnNext(remaining - 1), Rnd.get(2100, 5200));
		}
	}
	
	static class WhileLoop2
	{
		public static void spawnTvT2()
		{
			spawnNext(Config.COUNT_TVT_MYSTICMUSE);
		}
		
		private static void spawnNext(final int remaining)
		{
			if (remaining <= 0)
				return;
			spawnTvTMysticmuse();
			if (remaining > 1)
				ThreadPool.schedule(() -> spawnNext(remaining - 1), Rnd.get(2100, 5200));
		}
	}
	
	static class WhileLoop3
	{
		public static void spawnTvT3()
		{
			spawnNext(Config.COUNT_TVT_STORMSCREAM);
		}
		
		private static void spawnNext(final int remaining)
		{
			if (remaining <= 0)
				return;
			spawnTvTStormscream();
			if (remaining > 1)
				ThreadPool.schedule(() -> spawnNext(remaining - 1), Rnd.get(2100, 5200));
		}
	}
	
	public static PhantomOld createArchmage()
	{
		return createPhantomOfClass(PhantomClassProfile.getRandomCombatClass().getId());
	}
	
	public static PhantomOld createMysticmuse()
	{
		return createPhantomOfClass(PhantomClassProfile.getRandomCombatClass().getId());
	}
	
	public static PhantomOld createStormscream()
	{
		return createPhantomOfClass(PhantomClassProfile.getRandomCombatClass().getId());
	}
	
	private static PhantomOld createPhantomOfClass(int classId)
	{
		int objectId = IdFactory.getInstance().getNextId();
		String accountName = "AutoPilot";
		String playerName = PhantomNameManager.INSTANCE.getRandomAvailableName();
		
		final PlayerTemplate template = CharTemplateTable.getInstance().getTemplate(classId);
		PcAppearance app = getRandomAppearance(template.getRace());
		PhantomOld player = new PhantomOld(objectId, template, accountName, app);
		
		player.setName(playerName);
		player.setAccessLevel(Config.DEFAULT_ACCESS_LEVEL);
		PlayerNameTable.getInstance().addPlayer(objectId, accountName, playerName, player.getAccessLevel().getLevel());
		player.setBaseClass(player.getClassId());
		setLevel(player, 81);
		PhantomClassProfile.applyNativeSkills(player);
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
	
	public static PhantomOld spawnTvTArchmage()
	{
		L2GameClient client = new L2GameClient(null);
		client.setDetached(true);
		
		PhantomOld activeChar = createArchmage();
		activeChar.setClient(client);
		client.setActiveChar(activeChar);
		activeChar.setOnlineStatus(true, false);
		client.setState(GameClientState.IN_GAME);
		client.setAccountName(activeChar.getAccountName());
		World.getInstance().addPlayer(activeChar);
		activeChar.setIsPhantom(true);
		activeChar.setIsPhantomArchMageTvT(true);
		final PhantomClassProfile.Profile profile = PhantomClassProfile.getProfile(activeChar.getClassId());
		PhantomClassProfile.equipClassSet(activeChar);
		PhantomClassProfile.applyArchetypeBuffs(activeChar, profile.archetype);
		
		synchronized (_add_phantom)
		{
			_add_phantom.add(activeChar);
		}
		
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
		
		if (Config.PHANTOM_TITLE_PHANTOM_ATK)
		{
			if (Config.PHANTOM_TITLE_CONFIG)
				activeChar.setTitle(getFixTitle());
			else if (Rnd.get(100) < Config.PHANTOM_CHANCE_TITLE)
				activeChar.setTitle(PhantomTitleManager.INSTANCE.getRandomAvailableTitle());
		}
		
		Location localLocation = getRandomLoc();
		if (localLocation == null)
			return null;
		activeChar.spawnMe(localLocation.getX() + Rnd.get(-80, 80), localLocation.getY() + Rnd.get(-80, 80), localLocation.getZ());
		
		activeChar.setLastCords(activeChar.getX(), activeChar.getY(), activeChar.getZ());
		
		activeChar.onPlayerEnter();
		PhantomClassProfile.maintainSummonerPet(activeChar, profile);
		
		activeChar.heal();
		
		if (TvT.is_joining())
			TvT.addPlayer(activeChar, "");
	
		return activeChar;
	}
	
	public static PhantomOld spawnTvTMysticmuse()
	{
		L2GameClient client = new L2GameClient(null);
		client.setDetached(true);
		
		PhantomOld activeChar = createMysticmuse();
		activeChar.setClient(client);
		client.setActiveChar(activeChar);
		activeChar.setOnlineStatus(true, false);
		client.setState(GameClientState.IN_GAME);
		client.setAccountName(activeChar.getAccountName());
		World.getInstance().addPlayer(activeChar);
		activeChar.setIsPhantom(true);
		activeChar.setIsPhantomMysticMuseTvT(true);
		final PhantomClassProfile.Profile profile = PhantomClassProfile.getProfile(activeChar.getClassId());
		PhantomClassProfile.equipClassSet(activeChar);
		PhantomClassProfile.applyArchetypeBuffs(activeChar, profile.archetype);
		synchronized (_add_phantom)
		{
			_add_phantom.add(activeChar);
		}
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
		if (Config.PHANTOM_TITLE_PHANTOM_ATK)
		{
			if (Config.PHANTOM_TITLE_CONFIG)
				activeChar.setTitle(getFixTitle());
			else if (Rnd.get(100) < Config.PHANTOM_CHANCE_TITLE)
				activeChar.setTitle(PhantomTitleManager.INSTANCE.getRandomAvailableTitle());
		}
		Location localLocation = getRandomLoc();
		if (localLocation == null)
			return null;
		activeChar.spawnMe(localLocation.getX() + Rnd.get(-80, 80), localLocation.getY() + Rnd.get(-80, 80), localLocation.getZ());
		activeChar.setLastCords(activeChar.getX(), activeChar.getY(), activeChar.getZ());
		activeChar.onPlayerEnter();
		PhantomClassProfile.maintainSummonerPet(activeChar, profile);
		activeChar.heal();
		if (TvT.is_joining())
			TvT.addPlayer(activeChar, "");
		return activeChar;
	}
	
	public static PhantomOld spawnTvTStormscream()
	{
		return spawnTvTMysticmuse();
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
		if (player == null || !player.isOnline() || !player._inEventTvT || !TvT.is_started() || player.isDead() || player.isAttackP())
			return false;
		
		final List<Player> candidates = new ArrayList<>();
		for (Player candidate : player.getKnownType(Player.class))
		{
			if (candidate == null || candidate == player || candidate.isDead() || candidate.isSpawnProtected() || candidate.isPhantomAntBot() || candidate.getAppearance().getInvisible())
				continue;
			if (!candidate._inEventTvT || candidate._teamNameTvT.equals(player._teamNameTvT))
				continue;
			candidates.add(candidate);
		}
		
		final Player target = PhantomClassProfile.selectBalancedTarget(player, candidates);
		if (target == null)
		{
			if (player instanceof PhantomOld)
				PhantomClassProfile.releaseTarget((PhantomOld) player);
			player.stopMove(null);
			player.setTarget(null);
			player.getAI().setIntention(CtrlIntention.FOLLOW, null);
			
			if (Rnd.get(100) < Config.PHANTOM_MAGE_RANDOM_WALK)
			{
				if (player.isSpawnProtected())
					player.setSpawnProtection(false);
				player.rndWalkMonster();
				scheduleNext(player, () -> doCastlist(player), PhantomClassProfile.humanDelay(1600, 2400));
			}
			else
				scheduleNext(player, () -> doCastlist(player), PhantomClassProfile.humanDelay(800, 1400));
			
			return false;
		}
		
		if (player instanceof PhantomOld)
			PhantomClassProfile.assignTarget((PhantomOld) player, target);
		player.setTarget(target);
		player.setRunning();
		scheduleNext(player, () -> doCast(player, target), PhantomClassProfile.humanDelay(650, 1350));
		return true;
	}
	
	static void Seguir(final Player player, final Player target)
	{
		if (player == null || !player.isOnline() || !player._inEventTvT || !TvT.is_started() || player.isDead() || player.isAttackP())
			return;
		
		if (target != null && target.isOnline() && !target.isDead())
			player.getAI().setIntention(CtrlIntention.FOLLOW, target);
		
		scheduleNext(player, () -> doCastlist(player), 1200);
	}
	
	static void doCast(final Player player, final Player target)
	{
		if (player == null || !player.isOnline() || !player._inEventTvT || !TvT.is_started() || player.isDead())
			return;
		
		if (player instanceof PhantomOld)
		{
			final PhantomOld phantom = (PhantomOld) player;
			final Player priority = PhantomClassProfile.getPriorityAttacker(phantom);
			final Player activeTarget = (priority != null && priority._inEventTvT && !priority._teamNameTvT.equals(phantom._teamNameTvT)) ? priority : target;
			if (activeTarget == null || !activeTarget.isOnline() || activeTarget.isDead() || PhantomClassProfile.shouldSwitchTarget(phantom, activeTarget))
			{
				PhantomClassProfile.releaseTarget(phantom);
				phantom.stopMove(null);
				phantom.setTarget(null);
				scheduleNext(phantom, () -> doCastlist(phantom), PhantomClassProfile.humanDelay(350, 850));
				return;
			}
			PhantomClassProfile.assignTarget(phantom, activeTarget);
			final int delay = PhantomClassProfile.executeCombatTick(phantom, activeTarget);
			if (delay > 0)
			{
				if (activeTarget.isDead() || phantom.getTarget() == null)
				{
					PhantomClassProfile.releaseTarget(phantom);
					scheduleNext(phantom, () -> doCastlist(phantom), delay);
				}
				else
					scheduleNext(phantom, () -> doCast(phantom, activeTarget), delay);
			}
			return;
		}
	}
	
	static int Mage_Surrender(Player player, Player target, int skill_id, int skill_level, int delay, int random)
	{
		if (player.isSpawnProtected())
			player.setSpawnProtection(false);
		
		if (!player.isDead() && !player.isAllSkillsDisabled() && !player.isAttackP() && target != null && target.isOnline() && !target.isDead())
		{
			if (!checkRange(player, target))
				return 1200;
			if (!player.isDead() && player.isInsideRadius(target.getX(), target.getY(), target.getZ(), 900, false, false) && GeoEngine.getInstance().canSeeTarget(player, target))
			{
				if (!target.isInvul())
				{
					L2Skill skill = SkillTable.getInstance().getInfo(skill_id, skill_level);
					if (skill != null)
						skill.getEffects(target, target);
				}
				
				player.stopMove(null);
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				player.broadcastPacket(new MagicSkillUse(player, target, skill_id, skill_level, 500, 0, false));
				player.broadcastPacket(new MagicSkillUse(player, player, 2164, 1, 0, 0));
				if (target.getActingPlayer() != null)
					target.getActingPlayer().getAI().clientStartAutoAttack();
				player.getActingPlayer().getAI().clientStartAutoAttack();
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				return delay;
			}
		}
		return 0;
	}
	
	static int Archmage_Attack(Player player, Player target, int skill_id, int skill_level, int delay)
	{
		if (player.isSpawnProtected())
			player.setSpawnProtection(false);
		
		if (!player.isDead() && !player.isAllSkillsDisabled() && !player.isAttackP() && target != null && target.isOnline() && !target.isDead())
		{
			if (!checkRange(player, target))
				return 1200;
			if (!player.isDead() && player.isInsideRadius(target.getX(), target.getY(), target.getZ(), 900, false, false) && GeoEngine.getInstance().canSeeTarget(player, target) && TvT.is_started())
			{
				player.stopMove(null);
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				player.broadcastPacket(new MagicSkillUse(player, target, skill_id, skill_level, Config.PHANTOM_ARCHMAGE_EFFECT, 0, false));
				if (Config.ALLOW_PHANTOM_PLAYERS_EFFECT_SHOT)
					player.broadcastPacket(new MagicSkillUse(player, player, 2164, 1, 0, 0));
				if (target.getActingPlayer() != null)
					target.getActingPlayer().getAI().clientStartAutoAttack();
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
	
	static void Archmage_Target(Player player, Player target)
	{
		if (player == null || !player.isOnline() || !player._inEventTvT || !TvT.is_started() || player.isAttackP())
			return;
		
		if (target == null || !target.isOnline() || target.isDead() || player.getTarget() == null)
		{
			player.stopMove(null);
			player.setTarget(null);
			if (Rnd.get(100) < 60)
			{
				player.rndWalkTvT();
				scheduleNext(player, () -> doCastlist(player), 2500);
			}
			else
				scheduleNext(player, () -> doCastlist(player), 500);
			return;
		}
		
		if (GeoEngine.getInstance().canSeeTarget(player, target))
		{
			final int delay = Archmage_Attack(player, target, 1230, 1, Config.PHANTOM_ARCHMAGE_DANO_INTERVAL);
			scheduleNext(player, () -> Archmage_Target(player, target), Math.max(100, delay));
		}
		else
			Seguir(player, target);
	}
	
	static int Mysticmuse_Attack(Player player, Player target, int skill_id, int skill_level, int delay)
	{
		if (player.isSpawnProtected())
			player.setSpawnProtection(false);
		
		if (!player.isDead() && !player.isAllSkillsDisabled() && !player.isAttackP() && target != null && target.isOnline() && !target.isDead())
		{
			if (!checkRange(player, target))
				return 1200;
			if (!player.isDead() && player.isInsideRadius(target.getX(), target.getY(), target.getZ(), 900, false, false) && GeoEngine.getInstance().canSeeTarget(player, target) && TvT.is_started())
			{
				player.stopMove(null);
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				player.broadcastPacket(new MagicSkillUse(player, target, skill_id, skill_level, Config.PHANTOM_SPELLSINGER_EFFECT, 0, false));
				if (Config.ALLOW_PHANTOM_PLAYERS_EFFECT_SHOT)
					player.broadcastPacket(new MagicSkillUse(player, player, 2164, 1, 0, 0));
				if (target.getActingPlayer() != null)
					target.getActingPlayer().getAI().clientStartAutoAttack();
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
	
	static void Mysticmuse_Target(Player player, Player target)
	{
		if (player == null || !player.isOnline() || !player._inEventTvT || !TvT.is_started() || player.isAttackP())
			return;
		
		if (target == null || !target.isOnline() || target.isDead() || player.getTarget() == null)
		{
			player.stopMove(null);
			player.setTarget(null);
			if (Rnd.get(100) < 60)
			{
				player.rndWalkTvT();
				scheduleNext(player, () -> doCastlist(player), 2500);
			}
			else
				scheduleNext(player, () -> doCastlist(player), 500);
			return;
		}
		
		if (GeoEngine.getInstance().canSeeTarget(player, target))
		{
			final int delay = Mysticmuse_Attack(player, target, 1235, 1, Config.PHANTOM_SPELLSINGER_DANO_INTERVAL);
			scheduleNext(player, () -> Mysticmuse_Target(player, target), Math.max(100, delay));
		}
		else
			Seguir(player, target);
	}
	
	static int Stormscream_Attack(Player player, Player target, int skill_id, int skill_level, int delay)
	{
		if (player.isSpawnProtected())
			player.setSpawnProtection(false);
		
		if (!player.isDead() && !player.isAllSkillsDisabled() && !player.isAttackP() && target != null && target.isOnline() && !target.isDead())
		{
			if (!checkRange(player, target))
				return 1200;
			if (!player.isDead() && player.isInsideRadius(target.getX(), target.getY(), target.getZ(), 900, false, false) && GeoEngine.getInstance().canSeeTarget(player, target) && TvT.is_started())
			{
				player.stopMove(null);
				player.getAI().setIntention(CtrlIntention.FOLLOW, null);
				player.broadcastPacket(new MagicSkillUse(player, target, skill_id, skill_level, Config.PHANTOM_SPELLHOLLER_EFFECT, 0, false));
				if (Config.ALLOW_PHANTOM_PLAYERS_EFFECT_SHOT)
					player.broadcastPacket(new MagicSkillUse(player, player, 2164, 1, 0, 0));
				if (target.getActingPlayer() != null)
					target.getActingPlayer().getAI().clientStartAutoAttack();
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
	
	static void Stormscream_Target(Player player, Player target)
	{
		if (player == null || !player.isOnline() || !player._inEventTvT || !TvT.is_started() || player.isAttackP())
			return;
		
		if (target == null || !target.isOnline() || target.isDead() || player.getTarget() == null)
		{
			player.stopMove(null);
			player.setTarget(null);
			if (Rnd.get(100) < 60)
			{
				player.rndWalkTvT();
				scheduleNext(player, () -> doCastlist(player), 2500);
			}
			else
				scheduleNext(player, () -> doCastlist(player), 500);
			return;
		}
		
		if (GeoEngine.getInstance().canSeeTarget(player, target))
		{
			final int delay = Stormscream_Attack(player, target, 1239, 1, Config.PHANTOM_SPELLHOLLER_DANO_INTERVAL);
			scheduleNext(player, () -> Stormscream_Target(player, target), Math.max(100, delay));
		}
		else
			Seguir(player, target);
	}
	
	static boolean checkRange(Player player, Player target)
	{
		if (player.isDead() || target == null)
			return false;
		if (!player.isInsideRadius(target.getX(), target.getY(), target.getZ(), Config.PHANTOM_MAGE_RANGE, false, false) && !player.isMovementDisabled())
		{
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
	
	static Location getRandomLoc()
	{
		if (_PhantomsTownLoc.isEmpty())
			return null;
		return _PhantomsTownLoc.get(Rnd.get(0, _PhantomsTownLoc.size() - 1));
	}
	
}
