package com.l2jmega.gameserver.scripting.scripts.ai.individual;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.commons.random.Rnd;
import com.l2jmega.gameserver.data.DoorTable;
import com.l2jmega.gameserver.data.SkillTable;
import com.l2jmega.gameserver.instancemanager.GrandBossManager;
import com.l2jmega.gameserver.instancemanager.ZoneManager;
import com.l2jmega.gameserver.model.L2Skill;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.Attackable;
import com.l2jmega.gameserver.model.actor.Creature;
import com.l2jmega.gameserver.model.actor.Npc;
import com.l2jmega.gameserver.model.actor.ai.CtrlIntention;
import com.l2jmega.gameserver.model.actor.instance.GrandBoss;
import com.l2jmega.gameserver.model.actor.instance.Monster;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.zone.type.L2BossZone;
import com.l2jmega.gameserver.network.SystemMessageId;
import com.l2jmega.gameserver.network.clientpackets.Say2;
import com.l2jmega.gameserver.network.serverpackets.AbstractNpcInfo;
import com.l2jmega.gameserver.network.serverpackets.CreatureSay;
import com.l2jmega.gameserver.network.serverpackets.Earthquake;
import com.l2jmega.gameserver.network.serverpackets.MagicSkillCanceld;
import com.l2jmega.gameserver.network.serverpackets.MagicSkillUse;
import com.l2jmega.gameserver.network.serverpackets.NpcSay;
import com.l2jmega.gameserver.network.serverpackets.PlaySound;
import com.l2jmega.gameserver.network.serverpackets.SocialAction;
import com.l2jmega.gameserver.network.serverpackets.SpecialCamera;
import com.l2jmega.gameserver.network.serverpackets.SystemMessage;
import com.l2jmega.gameserver.scripting.scripts.ai.L2AttackableAIScript;
import com.l2jmega.gameserver.skills.AbnormalEffect;
import com.l2jmega.gameserver.templates.StatsSet;

import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Frintezza AI Modernized (Java 21) + PvP Mode.
 */
public class Frintezza extends L2AttackableAIScript
{
	
	private static final int[][] _invadeLoc =
	{
		{ 174102, -76039, -5105 },
		{ 173235, -76884, -5105 },
		{ 175003, -76933, -5105 },
		{ 174196, -76190, -5105 },
		{ 174013, -76120, -5105 },
		{ 173263, -75161, -5105 }
	};
	
	private static final int[][] _skill =
	{
		{
			5015,
			1,
			5000
		},
		{
			5015,
			4,
			5000
		},
		{
			5015,
			2,
			5000
		},
		{
			5015,
			5,
			5000
		},
		{
			5018,
			1,
			10000
		},
		{
			5016,
			1,
			5000
		},
		{
			5015,
			3,
			5000
		},
		{
			5015,
			6,
			5000
		},
		{
			5018,
			2,
			10000
		},
		{
			5019,
			1,
			10000
		},
		{
			5016,
			1,
			5000
		}
	};
	
	private static final int[][] _mobLoc =
	{
		{
			18328,
			172894,
			-76019,
			-5099,
			243
		},
		{
			18328,
			174095,
			-77279,
			-5099,
			-5099
		},
		{
			18328,
			174111,
			-74833,
			-5099,
			49043
		},
		{
			18328,
			175344,
			-76042,
			-5099,
			32847
		},
		{
			18330,
			173489,
			-76227,
			-5099,
			63565
		},
		{
			18330,
			173498,
			-75724,
			-5099,
			58498
		},
		{
			18330,
			174365,
			-76745,
			-5099,
			22424
		},
		{
			18330,
			174570,
			-75584,
			-5099,
			31968
		},
		{
			18330,
			174613,
			-76179,
			-5099,
			31471
		},
		{
			18332,
			173620,
			-75981,
			-5099,
			4588
		},
		{
			18332,
			173630,
			-76340,
			-5099,
			62454
		},
		{
			18332,
			173755,
			-75613,
			-5099,
			57892
		},
		{
			18332,
			173823,
			-76688,
			-5099,
			2411
		},
		{
			18332,
			174000,
			-75411,
			-5099,
			54718
		},
		{
			18332,
			174487,
			-75555,
			-5099,
			33861
		},
		{
			18332,
			174517,
			-76471,
			-5099,
			21893
		},
		{
			18332,
			174576,
			-76122,
			-5099,
			31176
		},
		{
			18332,
			174600,
			-75841,
			-5099,
			35927
		},
		{
			18329,
			173481,
			-76043,
			-5099,
			61312
		},
		{
			18329,
			173539,
			-75678,
			-5099,
			59524
		},
		{
			18329,
			173584,
			-76386,
			-5099,
			3041
		},
		{
			18329,
			173773,
			-75420,
			-5099,
			51115
		},
		{
			18329,
			173777,
			-76650,
			-5099,
			12588
		},
		{
			18329,
			174585,
			-76510,
			-5099,
			21704
		},
		{
			18329,
			174623,
			-75571,
			-5099,
			40141
		},
		{
			18329,
			174744,
			-76240,
			-5099,
			29202
		},
		{
			18329,
			174769,
			-75895,
			-5099,
			29572
		},
		{
			18333,
			173861,
			-76011,
			-5099,
			383
		},
		{
			18333,
			173872,
			-76461,
			-5099,
			8041
		},
		{
			18333,
			173898,
			-75668,
			-5099,
			51856
		},
		{
			18333,
			174422,
			-75689,
			-5099,
			42878
		},
		{
			18333,
			174460,
			-76355,
			-5099,
			27311
		},
		{
			18333,
			174483,
			-76041,
			-5099,
			30947
		},
		{
			18331,
			173515,
			-76184,
			-5099,
			6971
		},
		{
			18331,
			173516,
			-75790,
			-5099,
			3142
		},
		{
			18331,
			173696,
			-76675,
			-5099,
			6757
		},
		{
			18331,
			173766,
			-75502,
			-5099,
			60827
		},
		{
			18331,
			174473,
			-75321,
			-5099,
			37147
		},
		{
			18331,
			174493,
			-76505,
			-5099,
			34503
		},
		{
			18331,
			174568,
			-75654,
			-5099,
			41661
		},
		{
			18331,
			174584,
			-76263,
			-5099,
			31729
		},
		{
			18339,
			173892,
			-81592,
			-5099,
			50849
		},
		{
			18339,
			173958,
			-81820,
			-5099,
			7459
		},
		{
			18339,
			174128,
			-81805,
			-5099,
			21495
		},
		{
			18339,
			174245,
			-81566,
			-5099,
			41760
		},
		{
			18334,
			173264,
			-81529,
			-5099,
			1646
		},
		{
			18334,
			173265,
			-81656,
			-5099,
			441
		},
		{
			18334,
			173267,
			-81889,
			-5099,
			0
		},
		{
			18334,
			173271,
			-82015,
			-5099,
			65382
		},
		{
			18334,
			174867,
			-81655,
			-5099,
			32537
		},
		{
			18334,
			174868,
			-81890,
			-5099,
			32768
		},
		{
			18334,
			174869,
			-81485,
			-5099,
			32315
		},
		{
			18334,
			174871,
			-82017,
			-5099,
			33007
		},
		{
			18335,
			173074,
			-80817,
			-5099,
			8353
		},
		{
			18335,
			173128,
			-82702,
			-5099,
			5345
		},
		{
			18335,
			173181,
			-82544,
			-5099,
			65135
		},
		{
			18335,
			173191,
			-80981,
			-5099,
			6947
		},
		{
			18335,
			174859,
			-80889,
			-5099,
			24103
		},
		{
			18335,
			174924,
			-82666,
			-5099,
			38710
		},
		{
			18335,
			174947,
			-80733,
			-5099,
			22449
		},
		{
			18335,
			175096,
			-82724,
			-5099,
			42205
		},
		{
			18336,
			173435,
			-80512,
			-5099,
			65215
		},
		{
			18336,
			173440,
			-82948,
			-5099,
			417
		},
		{
			18336,
			173443,
			-83120,
			-5099,
			1094
		},
		{
			18336,
			173463,
			-83064,
			-5099,
			286
		},
		{
			18336,
			173465,
			-80453,
			-5099,
			174
		},
		{
			18336,
			173465,
			-83006,
			-5099,
			2604
		},
		{
			18336,
			173468,
			-82889,
			-5099,
			316
		},
		{
			18336,
			173469,
			-80570,
			-5099,
			65353
		},
		{
			18336,
			173469,
			-80628,
			-5099,
			166
		},
		{
			18336,
			173492,
			-83121,
			-5099,
			394
		},
		{
			18336,
			173493,
			-80683,
			-5099,
			0
		},
		{
			18336,
			173497,
			-80510,
			-5099,
			417
		},
		{
			18336,
			173499,
			-82947,
			-5099,
			0
		},
		{
			18336,
			173521,
			-83063,
			-5099,
			316
		},
		{
			18336,
			173523,
			-82889,
			-5099,
			128
		},
		{
			18336,
			173524,
			-80627,
			-5099,
			65027
		},
		{
			18336,
			173524,
			-83007,
			-5099,
			0
		},
		{
			18336,
			173526,
			-80452,
			-5099,
			64735
		},
		{
			18336,
			173527,
			-80569,
			-5099,
			65062
		},
		{
			18336,
			174602,
			-83122,
			-5099,
			33104
		},
		{
			18336,
			174604,
			-82949,
			-5099,
			33184
		},
		{
			18336,
			174609,
			-80514,
			-5099,
			33234
		},
		{
			18336,
			174609,
			-80684,
			-5099,
			32851
		},
		{
			18336,
			174629,
			-80627,
			-5099,
			33346
		},
		{
			18336,
			174632,
			-80570,
			-5099,
			32896
		},
		{
			18336,
			174632,
			-83066,
			-5099,
			32768
		},
		{
			18336,
			174635,
			-82893,
			-5099,
			33594
		},
		{
			18336,
			174636,
			-80456,
			-5099,
			32065
		},
		{
			18336,
			174639,
			-83008,
			-5099,
			33057
		},
		{
			18336,
			174660,
			-80512,
			-5099,
			33057
		},
		{
			18336,
			174661,
			-83121,
			-5099,
			32768
		},
		{
			18336,
			174663,
			-82948,
			-5099,
			32768
		},
		{
			18336,
			174664,
			-80685,
			-5099,
			32676
		},
		{
			18336,
			174687,
			-83008,
			-5099,
			32520
		},
		{
			18336,
			174691,
			-83066,
			-5099,
			32961
		},
		{
			18336,
			174692,
			-80455,
			-5099,
			33202
		},
		{
			18336,
			174692,
			-80571,
			-5099,
			32768
		},
		{
			18336,
			174693,
			-80630,
			-5099,
			32994
		},
		{
			18336,
			174693,
			-82889,
			-5099,
			32622
		},
		{
			18337,
			172837,
			-82382,
			-5099,
			58363
		},
		{
			18337,
			172867,
			-81123,
			-5099,
			64055
		},
		{
			18337,
			172883,
			-82495,
			-5099,
			64764
		},
		{
			18337,
			172916,
			-81033,
			-5099,
			7099
		},
		{
			18337,
			172940,
			-82325,
			-5099,
			58998
		},
		{
			18337,
			172946,
			-82435,
			-5099,
			58038
		},
		{
			18337,
			172971,
			-81198,
			-5099,
			14768
		},
		{
			18337,
			172992,
			-81091,
			-5099,
			9438
		},
		{
			18337,
			173032,
			-82365,
			-5099,
			59041
		},
		{
			18337,
			173064,
			-81125,
			-5099,
			5827
		},
		{
			18337,
			175014,
			-81173,
			-5099,
			26398
		},
		{
			18337,
			175061,
			-82374,
			-5099,
			43290
		},
		{
			18337,
			175096,
			-81080,
			-5099,
			24719
		},
		{
			18337,
			175169,
			-82453,
			-5099,
			37672
		},
		{
			18337,
			175172,
			-80972,
			-5099,
			32315
		},
		{
			18337,
			175174,
			-82328,
			-5099,
			41760
		},
		{
			18337,
			175197,
			-81157,
			-5099,
			27617
		},
		{
			18337,
			175245,
			-82547,
			-5099,
			40275
		},
		{
			18337,
			175249,
			-81075,
			-5099,
			28435
		},
		{
			18337,
			175292,
			-82432,
			-5099,
			42225
		},
		{
			18338,
			173014,
			-82628,
			-5099,
			11874
		},
		{
			18338,
			173033,
			-80920,
			-5099,
			10425
		},
		{
			18338,
			173095,
			-82520,
			-5099,
			49152
		},
		{
			18338,
			173115,
			-80986,
			-5099,
			9611
		},
		{
			18338,
			173144,
			-80894,
			-5099,
			5345
		},
		{
			18338,
			173147,
			-82602,
			-5099,
			51316
		},
		{
			18338,
			174912,
			-80825,
			-5099,
			24270
		},
		{
			18338,
			174935,
			-80899,
			-5099,
			18061
		},
		{
			18338,
			175016,
			-82697,
			-5099,
			39533
		},
		{
			18338,
			175041,
			-80834,
			-5099,
			25420
		},
		{
			18338,
			175071,
			-82549,
			-5099,
			39163
		},
		{
			18338,
			175154,
			-82619,
			-5099,
			36345
		}
	};
	
	private static final int SCARLET1 = 29046;
	private static final int SCARLET2 = 29047;
	private static final int FRINTEZZA = 29045;
	private static final int GUIDE = 32011;
	private static final int CUBE = 29061;
	
	private static final byte DORMANT = 0;
	private static final byte WAITING = 1;
	private static final byte FIGHTING = 2;
	private static final byte DEAD = 3;
	
	private static long _LastAction = 0L;
	private static int _Angle = 0;
	private static int _Heading = 0;
	private static int _LocCycle = 0;
	private static int _Bomber = 0;
	private static int _CheckDie = 0;
	private static int _OnCheck = 0;
	private static int _OnSong = 0;
	private static int _Abnormal = 0;
	private static int _OnMorph = 0;
	private static int _DeathHandled = 0;
	private static int _Scarlet_x = 0;
	private static int _Scarlet_y = 0;
	private static int _Scarlet_z = 0;
	private static int _Scarlet_h = 0;
	private static int _SecondMorph = 0;
	private static int _ThirdMorph = 0;
	private static final int ROOM1_ALARM_DEVICE_ID = 18328;
	private static final int ROOM1_ALARM_DEVICE_COUNT = 4;
	private static final int[] ROOM1_INNER_DOORS =
	{
		25150051, 25150052, 25150053, 25150054,
		25150055, 25150056, 25150057, 25150058
	};
	private static final int ROOM1_EXIT_DOOR = 25150042;
	private static final int ROOM2_ENTRY_DOOR = 25150043;
	private static final int ROOM2_EXIT_DOOR = 25150045;
	private static final int BOSS_ENTRY_DOOR = 25150046;
	
	private static final AtomicInteger _KillHallAlarmDevice = new AtomicInteger(0);
	private static final AtomicInteger _Room1CentralKilled = new AtomicInteger(0);
	private static final AtomicInteger _Room1CentralTotal = new AtomicInteger(0);
	private static final AtomicBoolean _Room1SpawnComplete = new AtomicBoolean(false);
	private static final AtomicBoolean _Room1GatesOpened = new AtomicBoolean(false);
	private static final AtomicBoolean _Room1ExitOpened = new AtomicBoolean(false);
	private static final Set<Integer> _Room1CentralMobs = ConcurrentHashMap.newKeySet();
	private static final Set<Integer> _Room1AlarmDevices = ConcurrentHashMap.newKeySet();
	private static final int ROOM2_CHOIR_PLAYER_ID = 18339;
	private static final int ROOM2_CHOIR_CAPTAIN_ID = 18334;
	private static final int ROOM2_CHOIR_PLAYER_REQUIRED = 2;
	private static final int ROOM2_CHOIR_CAPTAIN_REQUIRED = 8;
	
	private static final AtomicInteger _KillDarkChoirPlayer = new AtomicInteger(0);
	private static final AtomicInteger _KillDarkChoirCaptain = new AtomicInteger(0);
	private static final AtomicBoolean _Room2Wave2Opened = new AtomicBoolean(false);
	private static final AtomicBoolean _Room2ExitOpened = new AtomicBoolean(false);
	private static final Set<Integer> _Room2ChoirPlayers = ConcurrentHashMap.newKeySet();
	private static final Set<Integer> _Room2ChoirCaptains = ConcurrentHashMap.newKeySet();
	
	private static L2BossZone _Zone;
	private GrandBoss frintezza;
	private GrandBoss weakScarlet;
	private GrandBoss strongScarlet;
	private GrandBoss activeScarlet;
	private Monster demon1;
	private Monster demon2;
	private Monster demon3;
	private Monster demon4;
	private Monster portrait1;
	private Monster portrait2;
	private Monster portrait3;
	private Monster portrait4;
	private Npc _frintezzaDummy;
	private Npc _overheadDummy;
	private Npc _portraitDummy1;
	private Npc _portraitDummy3;
	private Npc _scarletDummy;
	
	private static final List<Player> _PlayersInside = new CopyOnWriteArrayList<>();
	private static final List<Npc> _Room1Mobs = new CopyOnWriteArrayList<>();
	private static final List<Npc> _Room2Mobs = new CopyOnWriteArrayList<>();
	private static final List<Attackable> Minions = new CopyOnWriteArrayList<>();
	
	public Frintezza()
	{
		super("ai/individual");
	}
	public static void announceGlobal(String text)
	{
		CreatureSay cs = new CreatureSay(0, Say2.CRITICAL_ANNOUNCE, "Frintezza: ", text);
		for (Player player : World.getInstance().getPlayers())
		{
			if (player != null && player.isOnline())
			{
				player.sendPacket(cs);
			}
		}
	}
	
	@Override
	protected void registerNpcs()
	{
		int[] mob =
		{
			SCARLET1,
			SCARLET2,
			FRINTEZZA,
			18328,
			18329,
			18330,
			18331,
			18332,
			18333,
			18334,
			18335,
			18336,
			18337,
			18338,
			18339,
			29048,
			29049,
			29050,
			29051
		};
		
		_Zone = ZoneManager.getInstance().getZoneById(110011, L2BossZone.class);
		addAttackId(mob);
		addKillId(mob);
		addStartNpc(GUIDE);
		addTalkId(GUIDE);
		addStartNpc(CUBE);
		addTalkId(CUBE);
		
		StatsSet info = GrandBossManager.getInstance().getStatsSet(FRINTEZZA);
		int status = GrandBossManager.getInstance().getBossStatus(FRINTEZZA);
		if (status == DEAD)
		{
			long temp = info.getLong("respawn_time") - System.currentTimeMillis();
			if (temp > 0L)
			{
				startQuestTimer("frintezza_unlock", temp, null, null, false);
			}
			else
			{
				GrandBossManager.getInstance().setBossStatus(FRINTEZZA, DORMANT);
			}
		}
		else if (status != DORMANT)
		{
			GrandBossManager.getInstance().setBossStatus(FRINTEZZA, DORMANT);
		}
	}
	
	@Override
	public String onAdvEvent(String event, Npc npc, Player player)
	{
		if (event.equalsIgnoreCase("waiting"))
		{
			startQuestTimer("camera_1", 30000L, npc, null, false);
			_Zone.broadcastPacket(new Earthquake(174232, -88020, -5116, 45, 27));
		}
		else if (event.equalsIgnoreCase("room1_spawn"))
		{
			if (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) != WAITING)
				return null;
			
			var cs = new CreatureSay(0, 1, "Hall Alarm Device", "Intruders! Sound the alarm!");
			_Zone.broadcastPacket(cs);
			// Alarm devices (indices 0..3) stay isolated behind closed inner doors
			spawnRoom1Range(0, 3, false);
			// Central hall initial wave (indices 4..17)
			spawnRoom1Range(4, 17, true);
			startQuestTimer("room1_spawn2", 1000L, npc, null, false);
			startQuestTimer("room1_spawn3", 2000L, npc, null, false);
			startQuestTimer("room1_spawn4", 3000L, npc, null, false);
		}
		else if (event.equalsIgnoreCase("room1_spawn2"))
		{
			if (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) != WAITING)
				return null;
			
			spawnRoom1Range(18, 26, true);
		}
		else if (event.equalsIgnoreCase("room1_spawn3"))
		{
			if (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) != WAITING)
				return null;
			
			spawnRoom1Range(27, 32, true);
		}
		else if (event.equalsIgnoreCase("room1_spawn4"))
		{
			if (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) != WAITING)
				return null;
			
			spawnRoom1Range(33, 40, true);
			_Room1SpawnComplete.set(true);
			checkRoom1CentralWaveCleared();
		}
		else if (event.equalsIgnoreCase("room2_spawn"))
		{
			if (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) != WAITING)
				return null;
			
			spawnRoom2Range(41, 44);
		}
		else if (event.equalsIgnoreCase("room2_spawn2"))
		{
			if (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) != WAITING)
				return null;
			
			spawnRoom2Range(45, 131);
		}
		else if (event.equalsIgnoreCase("room1_del"))
		{
			cancelRoom1SpawnTimers();
			for (Npc mob : _Room1Mobs)
			{
				if (mob != null)
				{
					mob.deleteMe();
				}
			}
			_Room1Mobs.clear();
			_Room1CentralMobs.clear();
			_Room1AlarmDevices.clear();
		}
		else if (event.equalsIgnoreCase("room2_del"))
		{
			cancelRoom2SpawnTimers();
			for (Npc mob : _Room2Mobs)
			{
				if (mob != null)
				{
					mob.deleteMe();
				}
			}
			_Room2Mobs.clear();
			_Room2ChoirPlayers.clear();
			_Room2ChoirCaptains.clear();
		}
		else if (event.equalsIgnoreCase("rooms_del"))
		{
			if (demon1 != null)
				demon1.deleteMe();
			if (demon2 != null)
				demon2.deleteMe();
			if (demon3 != null)
				demon3.deleteMe();
			if (demon4 != null)
				demon4.deleteMe();
			if (portrait1 != null)
				portrait1.deleteMe();
			if (portrait2 != null)
				portrait2.deleteMe();
			if (portrait3 != null)
				portrait3.deleteMe();
			if (portrait4 != null)
				portrait4.deleteMe();
			if (frintezza != null)
				frintezza.deleteMe();
			if (weakScarlet != null)
				weakScarlet.deleteMe();
			if (strongScarlet != null)
				strongScarlet.deleteMe();
			
			if (_frintezzaDummy != null)
				_frintezzaDummy.deleteMe();
			if (_overheadDummy != null)
				_overheadDummy.deleteMe();
			if (_portraitDummy1 != null)
				_portraitDummy1.deleteMe();
			if (_portraitDummy3 != null)
				_portraitDummy3.deleteMe();
			if (_scarletDummy != null)
				_scarletDummy.deleteMe();
			
			demon1 = null;
			demon2 = null;
			demon3 = null;
			demon4 = null;
			portrait1 = null;
			portrait2 = null;
			portrait3 = null;
			portrait4 = null;
			frintezza = null;
			weakScarlet = null;
			strongScarlet = null;
			activeScarlet = null;
			_frintezzaDummy = null;
			_overheadDummy = null;
			_portraitDummy1 = null;
			_portraitDummy3 = null;
			_scarletDummy = null;
		}
		else if (event.equalsIgnoreCase("room3_del"))
		{
			startQuestTimer("rooms_del", 100, npc, null, false);
		}
		else if (event.equalsIgnoreCase("clean"))
		{
			_LastAction = 0L;
			_LocCycle = 0;
			_CheckDie = 0;
			_OnCheck = 0;
			_Abnormal = 0;
			_OnMorph = 0;
			_DeathHandled = 0;
			_SecondMorph = 0;
			_ThirdMorph = 0;
			resetRoomState();
			_PlayersInside.clear();
		}
		else if (event.equalsIgnoreCase("close"))
		{
			closeAllDoors();
		}
		else if (event.equalsIgnoreCase("loc_check"))
		{
			if (npc != null && GrandBossManager.getInstance().getBossStatus(FRINTEZZA) == FIGHTING)
			{
				if (!_Zone.isInsideZone(npc) || (npc.getX() < 171932) || (npc.getX() > 176532) || (npc.getY() < -90320) || (npc.getY() > -85720) || (npc.getZ() < -5130))
				{
					npc.teleToLocation(174232, -88020, -5116, 0);
				}
			}
		}
		else if (event.equalsIgnoreCase("monitor_activity"))
		{
			long currentTime = System.currentTimeMillis();
			boolean allDead = true;
			boolean hasPlayers = false;
			
			_PlayersInside.removeIf(p -> p == null || !p.isOnline());
			
			if (!_PlayersInside.isEmpty())
			{
				hasPlayers = true;
				for (Player p : _PlayersInside)
				{
					if (!p.isDead())
					{
						allDead = false;
						break;
					}
				}
			}
			
			// REGRA: Inatividade
			if (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) != DEAD && hasPlayers && (currentTime - _LastAction > 20 * 60 * 1000))
			{
				announceGlobal("Frintezza Instance closed due to inactivity!");
				startQuestTimer("room_final", 1000L, npc, null, false);
				return null;
			}
			
			// REGRA: Todos mortos
			if (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) != DEAD && hasPlayers && allDead)
			{
				if (currentTime - _LastAction > 10 * 60 * 1000)
				{
					announceGlobal("Frintezza Challengers have fallen. Instance reset.");
					startQuestTimer("room_final", 1000L, npc, null, false);
					return null;
				}
			}
			
			if (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) != DORMANT)
			{
				startQuestTimer("monitor_activity", 60000L, npc, null, false);
			}
			
		}
		else if (event.equalsIgnoreCase("camera_1"))
		{
			GrandBossManager.getInstance().setBossStatus(FRINTEZZA, FIGHTING);
			_frintezzaDummy = addSpawn(29052, 174240, -89805, -5022, 16048, false, 0L, false);
			_frintezzaDummy.setIsInvul(false);
			_frintezzaDummy.setIsImmobilized(false);
			
			_overheadDummy = addSpawn(29052, 174232, -88020, -5110, 16384, false, 0L, false);
			_overheadDummy.setIsInvul(false);
			_overheadDummy.setIsImmobilized(false);
			_overheadDummy.setCollisionHeight(600.0D);
			_Zone.broadcastPacket(new AbstractNpcInfo.NpcInfo(_overheadDummy, null));
			
			_portraitDummy1 = addSpawn(29052, 172450, -87890, -5110, 16048, false, 0L, false);
			_portraitDummy1.setIsImmobilized(false);
			_portraitDummy1.setIsInvul(false);
			
			_portraitDummy3 = addSpawn(29052, 176012, -87890, -5110, 16048, false, 0L, false);
			_portraitDummy3.setIsImmobilized(false);
			_portraitDummy3.setIsInvul(false);
			
			_scarletDummy = addSpawn(29053, 174232, -88020, -5110, 16384, false, 0L, false);
			_scarletDummy.setIsInvul(false);
			_scarletDummy.setIsImmobilized(false);
			
			startQuestTimer("stop_pc", 0L, npc, null, false);
			startQuestTimer("camera_2", 1000L, _overheadDummy, null, false);
		}
		else if (event.equalsIgnoreCase("camera_2"))
		{
			if (_overheadDummy != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(_overheadDummy.getObjectId(), 0, 75, -89, 0, 100, 0, 0, 1, 0));
				startQuestTimer("camera_2b", 0L, _overheadDummy, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_2b"))
		{
			if (_overheadDummy != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(_overheadDummy.getObjectId(), 0, 75, -89, 0, 100, 0, 0, 1, 0));
				startQuestTimer("camera_3", 0L, _overheadDummy, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_3"))
		{
			if (_overheadDummy == null)
				return null;
			_Zone.broadcastPacket(new SpecialCamera(_overheadDummy.getObjectId(), 300, 90, -10, 6500, 7000, 0, 0, 1, 0));
			frintezza = ((GrandBoss) addSpawn(FRINTEZZA, 174240, -89805, -5022, 16048, false, 0L, false));
			GrandBossManager.getInstance().addBoss(frintezza);
			frintezza.setIsImmobilized(true);
			frintezza.setIsInvul(true);
			frintezza.disableAllSkills();
			
			demon2 = ((Monster) addSpawn(29051, 175876, -88713, -5100, 28205, false, 0L, false));
			demon2.setIsImmobilized(true);
			demon2.disableAllSkills();
			
			demon3 = ((Monster) addSpawn(29051, 172608, -88702, -5100, 64817, false, 0L, false));
			demon3.setIsImmobilized(true);
			demon3.disableAllSkills();
			
			demon1 = ((Monster) addSpawn(29050, 175833, -87165, -5100, 35048, false, 0L, false));
			demon1.setIsImmobilized(true);
			demon1.disableAllSkills();
			
			demon4 = ((Monster) addSpawn(29050, 172634, -87165, -5100, 57730, false, 0L, false));
			demon4.setIsImmobilized(true);
			demon4.disableAllSkills();
			
			startQuestTimer("camera_4", 6500L, _overheadDummy, null, false);
		}
		else if (event.equalsIgnoreCase("camera_4"))
		{
			if (_frintezzaDummy != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(_frintezzaDummy.getObjectId(), 1800, 90, 8, 6500, 7000, 0, 0, 1, 0));
				startQuestTimer("camera_5", 900L, _frintezzaDummy, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_5"))
		{
			if (_frintezzaDummy != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(_frintezzaDummy.getObjectId(), 140, 90, 10, 2500, 4500, 0, 0, 1, 0));
				startQuestTimer("camera_5b", 4000L, _frintezzaDummy, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_5b"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 40, 75, -10, 0, 1000, 0, 0, 1, 0));
				startQuestTimer("camera_6", 0L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_6"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 40, 75, -10, 0, 12000, 0, 0, 1, 0));
				startQuestTimer("camera_7", 1350L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_7"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SocialAction(frintezza, 2));
				startQuestTimer("camera_8", 7000L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_8"))
		{
			if (frintezza != null)
				startQuestTimer("camera_9", 1000L, frintezza, null, false);
			if (_frintezzaDummy != null)
			{
				_frintezzaDummy.deleteMe();
				_frintezzaDummy = null;
			}
		}
		else if (event.equalsIgnoreCase("camera_9"))
		{
			if (demon2 != null)
				_Zone.broadcastPacket(new SocialAction(demon2, 1));
			if (demon3 != null)
				_Zone.broadcastPacket(new SocialAction(demon3, 1));
			if (frintezza != null)
				startQuestTimer("camera_9b", 400L, frintezza, null, false);
		}
		else if (event.equalsIgnoreCase("camera_9b"))
		{
			if (demon1 != null)
				_Zone.broadcastPacket(new SocialAction(demon1, 1));
			if (demon4 != null)
				_Zone.broadcastPacket(new SocialAction(demon4, 1));
			if (_portraitDummy1 != null && _portraitDummy3 != null)
			{
				for (Creature pc : _Zone.getCharactersInside())
				{
					if (pc instanceof Player)
					{
						if (pc.getX() < 174232)
							pc.broadcastPacket(new SpecialCamera(_portraitDummy1.getObjectId(), 1000, 118, 0, 0, 1000, 0, 0, 1, 0));
						else
							pc.broadcastPacket(new SpecialCamera(_portraitDummy3.getObjectId(), 1000, 62, 0, 0, 1000, 0, 0, 1, 0));
					}
				}
			}
			if (frintezza != null)
				startQuestTimer("camera_9c", 0L, frintezza, null, false);
		}
		else if (event.equalsIgnoreCase("camera_9c"))
		{
			if (_portraitDummy1 != null && _portraitDummy3 != null)
			{
				for (Creature pc : _Zone.getCharactersInside())
				{
					if (pc instanceof Player)
					{
						if (pc.getX() < 174232)
							pc.broadcastPacket(new SpecialCamera(_portraitDummy1.getObjectId(), 1000, 118, 0, 0, 10000, 0, 0, 1, 0));
						else
							pc.broadcastPacket(new SpecialCamera(_portraitDummy3.getObjectId(), 1000, 62, 0, 0, 10000, 0, 0, 1, 0));
					}
				}
			}
			if (frintezza != null)
				startQuestTimer("camera_10", 2000L, frintezza, null, false);
		}
		else if (event.equalsIgnoreCase("camera_10"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 240, 90, 0, 0, 1000, 0, 0, 1, 0));
				startQuestTimer("camera_11", 0L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_11"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 240, 90, 25, 5500, 10000, 0, 0, 1, 0));
				_Zone.broadcastPacket(new SocialAction(frintezza, 3));
				startQuestTimer("camera_12", 4500L, frintezza, null, false);
			}
			if (_portraitDummy1 != null)
			{
				_portraitDummy1.deleteMe();
				_portraitDummy1 = null;
			}
			if (_portraitDummy3 != null)
			{
				_portraitDummy3.deleteMe();
				_portraitDummy3 = null;
			}
		}
		else if (event.equalsIgnoreCase("camera_12"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 100, 195, 35, 0, 10000, 0, 0, 1, 0));
				startQuestTimer("camera_13", 700L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_13"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 100, 195, 35, 0, 10000, 0, 0, 1, 0));
				startQuestTimer("camera_14", 1300L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_14"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 120, 180, 45, 1500, 10000, 0, 0, 1, 0));
				_Zone.broadcastPacket(new MagicSkillUse(frintezza, frintezza, 5006, 1, 34000, 0));
				startQuestTimer("camera_16", 1500L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_16"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 520, 135, 45, 8000, 10000, 0, 0, 1, 0));
				startQuestTimer("camera_17", 7500L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_17"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 1500, 110, 25, 10000, 13000, 0, 0, 1, 0));
				startQuestTimer("camera_18", 9500L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_18"))
		{
			if (_overheadDummy != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(_overheadDummy.getObjectId(), 930, 160, -20, 0, 1000, 0, 0, 1, 0));
				startQuestTimer("camera_18b", 0L, _overheadDummy, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_18b"))
		{
			if (_overheadDummy == null || _scarletDummy == null)
				return null;
			_Zone.broadcastPacket(new SpecialCamera(_overheadDummy.getObjectId(), 600, 180, -25, 0, 10000, 0, 0, 1, 0));
			_Zone.broadcastPacket(new MagicSkillUse(_scarletDummy, _overheadDummy, 5004, 1, 5800, 0));
			weakScarlet = ((GrandBoss) addSpawn(SCARLET1, 174232, -88020, -5110, 16384, false, 0L, true));
			GrandBossManager.getInstance().addBoss(weakScarlet);
			weakScarlet.setIsInvul(true);
			weakScarlet.setIsImmobilized(true);
			weakScarlet.disableAllSkills();
			activeScarlet = weakScarlet;
			startQuestTimer("camera_19", 2400L, _scarletDummy, null, false);
			startQuestTimer("camera_19b", 5000L, _scarletDummy, null, false);
		}
		else if (event.equalsIgnoreCase("camera_19"))
		{
			if (weakScarlet != null)
				weakScarlet.teleToLocation(174232, -88020, -5110, 0);
		}
		else if (event.equalsIgnoreCase("camera_19b"))
		{
			if (_scarletDummy != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(_scarletDummy.getObjectId(), 800, 180, 10, 1000, 10000, 0, 0, 1, 0));
				startQuestTimer("camera_20", 2100L, _scarletDummy, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_20"))
		{
			if (weakScarlet != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(weakScarlet.getObjectId(), 300, 60, 8, 0, 10000, 0, 0, 1, 0));
				startQuestTimer("camera_21", 2000L, weakScarlet, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_21"))
		{
			if (weakScarlet != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(weakScarlet.getObjectId(), 500, 90, 10, 3000, 5000, 0, 0, 1, 0));
				startQuestTimer("camera_22", 3000L, weakScarlet, null, false);
			}
		}
		else if (event.equalsIgnoreCase("camera_22"))
		{
			portrait2 = ((Monster) addSpawn(29049, 175876, -88713, -5000, 28205, false, 0L, false));
			portrait2.setIsImmobilized(true);
			portrait2.disableAllSkills();
			portrait3 = ((Monster) addSpawn(29049, 172608, -88702, -5000, 64817, false, 0L, false));
			portrait3.setIsImmobilized(true);
			portrait3.disableAllSkills();
			portrait1 = ((Monster) addSpawn(29048, 175833, -87165, -5000, 35048, false, 0L, false));
			portrait1.setIsImmobilized(true);
			portrait1.disableAllSkills();
			portrait4 = ((Monster) addSpawn(29048, 172634, -87165, -5000, 57730, false, 0L, false));
			portrait4.setIsImmobilized(true);
			portrait4.disableAllSkills();
			
			if (_overheadDummy != null)
			{
				_overheadDummy.deleteMe();
				_overheadDummy = null;
			}
			if (_scarletDummy != null)
			{
				_scarletDummy.deleteMe();
				_scarletDummy = null;
			}
			
			if (weakScarlet != null)
			{
				startQuestTimer("camera_23", 2000L, weakScarlet, null, false);
				startQuestTimer("start_pc", 2000L, weakScarlet, null, false);
				startQuestTimer("loc_check", 60000L, weakScarlet, null, true);
				startQuestTimer("skill01", 10000 + Rnd.get(10000), weakScarlet, null, false);
			}
			if (frintezza != null)
				startQuestTimer("songs_play", 10000 + Rnd.get(10000), frintezza, null, false);
		}
		else if (event.equalsIgnoreCase("camera_23"))
		{
			demon1.setIsImmobilized(false);
			demon2.setIsImmobilized(false);
			demon3.setIsImmobilized(false);
			demon4.setIsImmobilized(false);
			demon1.enableAllSkills();
			demon2.enableAllSkills();
			demon3.enableAllSkills();
			demon4.enableAllSkills();
			
			portrait1.setIsImmobilized(false);
			portrait2.setIsImmobilized(false);
			portrait3.setIsImmobilized(false);
			portrait4.setIsImmobilized(false);
			portrait1.enableAllSkills();
			portrait2.enableAllSkills();
			portrait3.enableAllSkills();
			portrait4.enableAllSkills();
			
			weakScarlet.setIsInvul(false);
			weakScarlet.setIsImmobilized(false);
			weakScarlet.enableAllSkills();
			weakScarlet.setRunning();
			
			startQuestTimer("spawn_minion", 20000L, portrait1, null, false);
			startQuestTimer("spawn_minion", 20000L, portrait2, null, false);
			startQuestTimer("spawn_minion", 20000L, portrait3, null, false);
			startQuestTimer("spawn_minion", 20000L, portrait4, null, false);
		}
		else if (event.equalsIgnoreCase("stop_pc"))
		{
			for (Creature cha : _Zone.getCharactersInside())
			{
				cha.abortAttack();
				cha.abortCast();
				cha.disableAllSkills();
				cha.setTarget(null);
				cha.stopMove(null);
				cha.setIsImmobilized(true);
				cha.getAI().setIntention(CtrlIntention.IDLE);
			}
		}
		else if (event.equalsIgnoreCase("stop_npc"))
		{
			_Heading = npc.getHeading();
			if (_Heading < 32768)
				_Angle = Math.abs(180 - (int) (_Heading / 182.044444444D));
			else
				_Angle = Math.abs(540 - (int) (_Heading / 182.044444444D));
		}
		else if (event.equalsIgnoreCase("start_pc"))
		{
			for (Creature cha : _Zone.getCharactersInside())
			{
				if (cha != frintezza)
				{
					cha.enableAllSkills();
					cha.setIsImmobilized(false);
				}
			}
		}
		else if (event.equalsIgnoreCase("start_npc"))
		{
			npc.setRunning();
			npc.setIsInvul(false);
		}
		else if (event.equalsIgnoreCase("morph_end"))
		{
			_OnMorph = 0;
		}
		else if (event.equalsIgnoreCase("morph_01"))
		{
			if (weakScarlet != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(weakScarlet.getObjectId(), 250, _Angle, 12, 2000, 15000, 0, 0, 1, 0));
				startQuestTimer("morph_02", 3000L, weakScarlet, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_02"))
		{
			if (weakScarlet != null)
			{
				_Zone.broadcastPacket(new SocialAction(weakScarlet, 1));
				weakScarlet.setRHandId(7903);
				startQuestTimer("morph_03", 4000L, weakScarlet, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_03"))
		{
			if (weakScarlet != null)
				startQuestTimer("morph_04", 1500L, weakScarlet, null, false);
		}
		else if (event.equalsIgnoreCase("morph_04"))
		{
			if (weakScarlet != null)
			{
				_Zone.broadcastPacket(new SocialAction(weakScarlet, 4));
				L2Skill skill = SkillTable.getInstance().getInfo(5017, 1);
				if (skill != null)
				{
					skill.getEffects(weakScarlet, weakScarlet);
				}
				startQuestTimer("morph_end", 6000L, weakScarlet, null, false);
				startQuestTimer("start_pc", 3000L, weakScarlet, null, false);
				startQuestTimer("start_npc", 3000L, weakScarlet, null, false);
				startQuestTimer("skill02", 10000 + Rnd.get(10000), weakScarlet, null, false);
			}
			if (frintezza != null)
				startQuestTimer("songs_play", 10000 + Rnd.get(10000), frintezza, null, false);
		}
		else if (event.equalsIgnoreCase("morph_05a"))
		{
			if (frintezza != null)
				_Zone.broadcastPacket(new SocialAction(frintezza, 4));
		}
		else if (event.equalsIgnoreCase("morph_05"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 250, 120, 15, 0, 1000, 0, 0, 1, 0));
				startQuestTimer("morph_06", 0L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_06"))
		{
			if (frintezza == null || weakScarlet == null)
				return null;
			_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 250, 120, 15, 0, 10000, 0, 0, 1, 0));
			cancelQuestTimers("loc_check");
			
			_Zone.broadcastPacket(new NpcSay(weakScarlet.getObjectId(), Say2.SHOUT, weakScarlet.getNpcId(), "You are stronger than I expected.. Witness my true power!"));
			
			_Scarlet_x = weakScarlet.getX();
			_Scarlet_y = weakScarlet.getY();
			_Scarlet_z = weakScarlet.getZ();
			_Scarlet_h = weakScarlet.getHeading();
			weakScarlet.deleteMe();
			weakScarlet = null;
			activeScarlet = null;
			
			weakScarlet = ((GrandBoss) addSpawn(SCARLET1, _Scarlet_x, _Scarlet_y, _Scarlet_z, _Scarlet_h, false, 0L, false));
			weakScarlet.setIsInvul(true);
			weakScarlet.setIsImmobilized(true);
			weakScarlet.disableAllSkills();
			weakScarlet.setRHandId(7903);
			
			startQuestTimer("morph_07", 7000L, frintezza, null, false);
		}
		else if (event.equalsIgnoreCase("morph_07"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new MagicSkillUse(frintezza, frintezza, 5006, 1, 34000, 0));
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 500, 70, 15, 3000, 10000, 0, 0, 1, 0));
				startQuestTimer("morph_08", 3000L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_08"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 2500, 90, 12, 6000, 10000, 0, 0, 1, 0));
				startQuestTimer("morph_09", 3000L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_09"))
		{
			if (weakScarlet != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(weakScarlet.getObjectId(), 250, _Angle, 12, 0, 1000, 0, 0, 1, 0));
				startQuestTimer("morph_10", 0L, weakScarlet, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_10"))
		{
			if (weakScarlet != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(weakScarlet.getObjectId(), 250, _Angle, 12, 0, 10000, 0, 0, 1, 0));
				startQuestTimer("morph_11", 500L, weakScarlet, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_11"))
		{
			if (weakScarlet != null)
			{
				weakScarlet.doDie(weakScarlet);
				_Zone.broadcastPacket(new SpecialCamera(weakScarlet.getObjectId(), 450, _Angle, 14, 8000, 8000, 0, 0, 1, 0));
				startQuestTimer("morph_12", 6250L, weakScarlet, null, false);
				startQuestTimer("morph_13", 7200L, weakScarlet, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_12"))
		{
			if (weakScarlet != null)
			{
				weakScarlet.deleteMe();
				weakScarlet = null;
			}
		}
		else if (event.equalsIgnoreCase("morph_13"))
		{
			strongScarlet = ((GrandBoss) addSpawn(SCARLET2, _Scarlet_x, _Scarlet_y, _Scarlet_z, _Scarlet_h, false, 0L, false));
			GrandBossManager.getInstance().addBoss(strongScarlet);
			strongScarlet.setIsInvul(true);
			strongScarlet.setIsImmobilized(true);
			strongScarlet.disableAllSkills();
			activeScarlet = strongScarlet;
			
			_Zone.broadcastPacket(new SpecialCamera(strongScarlet.getObjectId(), 450, _Angle, 12, 500, 14000, 0, 0, 1, 0));
			startQuestTimer("morph_14", 3000L, strongScarlet, null, false);
			startQuestTimer("loc_check", 60000L, strongScarlet, null, true);
		}
		else if (event.equalsIgnoreCase("morph_14"))
		{
			if (strongScarlet != null)
				startQuestTimer("morph_15", 5100L, strongScarlet, null, false);
		}
		else if (event.equalsIgnoreCase("morph_15"))
		{
			if (strongScarlet != null)
			{
				_Zone.broadcastPacket(new SocialAction(strongScarlet, 2));
				_Zone.broadcastPacket(new NpcSay(strongScarlet.getObjectId(), Say2.SHOUT, strongScarlet.getNpcId(), "DIE MORTALS!"));
				
				L2Skill skill = SkillTable.getInstance().getInfo(5017, 1);
				if (skill != null)
				{
					skill.getEffects(strongScarlet, strongScarlet);
				}
				startQuestTimer("morph_end", 9000L, strongScarlet, null, false);
				startQuestTimer("start_pc", 6000L, strongScarlet, null, false);
				startQuestTimer("start_npc", 6000L, strongScarlet, null, false);
				startQuestTimer("skill03", 10000 + Rnd.get(10000), strongScarlet, null, false);
			}
			if (frintezza != null)
				startQuestTimer("songs_play", 10000 + Rnd.get(10000), frintezza, null, false);
		}
		else if (event.equalsIgnoreCase("morph_16"))
		{
			if (strongScarlet != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(strongScarlet.getObjectId(), 300, _Angle - 180, 5, 0, 7000, 0, 0, 1, 0));
				startQuestTimer("morph_17", 0L, strongScarlet, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_17"))
		{
			if (strongScarlet != null)
				_Zone.broadcastPacket(new SpecialCamera(strongScarlet.getObjectId(), 200, _Angle, 85, 4000, 10000, 0, 0, 1, 0));
			if (frintezza != null)
			{
				startQuestTimer("morph_17b", 7400L, frintezza, null, false);
				startQuestTimer("morph_18", 7500L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_17b"))
		{
			if (frintezza != null)
				frintezza.doDie(frintezza);
		}
		else if (event.equalsIgnoreCase("morph_18"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 100, 120, 5, 0, 7000, 0, 0, 1, 0));
				startQuestTimer("morph_19", 0L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_19"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 100, 90, 5, 5000, 15000, 0, 0, 1, 0));
				startQuestTimer("morph_20", 7000L, frintezza, null, false);
				startQuestTimer("spawn_cubes", 7000L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("morph_20"))
		{
			if (frintezza != null)
			{
				_Zone.broadcastPacket(new SpecialCamera(frintezza.getObjectId(), 900, 90, 25, 7000, 10000, 0, 0, 1, 0));
				startQuestTimer("start_pc", 7000L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("songs_play"))
		{
			if ((frintezza != null) && (!frintezza.isDead()) && (_OnMorph == 0))
			{
				_OnSong = Rnd.get(1, 5);
				if ((_OnSong == 1) && (_ThirdMorph == 1) && (strongScarlet != null) && (!strongScarlet.isDead()) && (strongScarlet.getCurrentHp() < strongScarlet.getMaxHp() * 0.6D) && (Rnd.get(100) < 80))
				{
					_Zone.broadcastPacket(new MagicSkillUse(frintezza, frintezza, 5007, 1, 32000, 0));
					startQuestTimer("songs_effect", 5000L, frintezza, null, false);
					startQuestTimer("songs_play", 32000 + Rnd.get(10000), frintezza, null, false);
				}
				else if ((_OnSong == 2) || (_OnSong == 3))
				{
					_Zone.broadcastPacket(new MagicSkillUse(frintezza, frintezza, 5007, _OnSong, 32000, 0));
					startQuestTimer("songs_effect", 5000L, frintezza, null, false);
					startQuestTimer("songs_play", 32000 + Rnd.get(10000), frintezza, null, false);
				}
				else if ((_OnSong == 4) && (_SecondMorph == 1))
				{
					_Zone.broadcastPacket(new MagicSkillUse(frintezza, frintezza, 5007, 4, 31000, 0));
					startQuestTimer("songs_effect", 5000L, frintezza, null, false);
					startQuestTimer("songs_play", 31000 + Rnd.get(10000), frintezza, null, false);
				}
				else if ((_OnSong == 5) && (_ThirdMorph == 1) && (_Abnormal == 0))
				{
					_Abnormal = 1;
					_Zone.broadcastPacket(new MagicSkillUse(frintezza, frintezza, 5007, 5, 35000, 0));
					startQuestTimer("songs_effect", 5000L, frintezza, null, false);
					startQuestTimer("songs_play", 35000 + Rnd.get(10000), frintezza, null, false);
				}
				else
				{
					startQuestTimer("songs_play", 5000 + Rnd.get(5000), frintezza, null, false);
				}
			}
		}
		else if (event.equalsIgnoreCase("songs_effect"))
		{
			L2Skill skill = SkillTable.getInstance().getInfo(5008, _OnSong);
			if (skill == null)
				return null;
			
			if ((_OnSong == 1) || (_OnSong == 2) || (_OnSong == 3))
			{
				if ((frintezza != null) && (!frintezza.isDead()) && (activeScarlet != null) && (!activeScarlet.isDead()))
					skill.getEffects(frintezza, activeScarlet);
			}
			else if (_OnSong == 4)
			{
				for (Creature cha : _Zone.getCharactersInside())
				{
					if ((cha instanceof Player) && (Rnd.get(100) < 40))
					{
						skill.getEffects(frintezza, cha);
						cha.sendPacket(SystemMessage.getSystemMessage(SystemMessageId.YOU_FEEL_S1_EFFECT).addSkillName(5008, 4));
					}
				}
			}
			else if (_OnSong == 5)
			{
				for (Creature cha : _Zone.getCharactersInside())
				{
					if ((cha instanceof Player) && (Rnd.get(100) < 40))
					{
						cha.abortAttack();
						cha.abortCast();
						cha.disableAllSkills();
						cha.stopMove(null);
						cha.setIsParalyzed(true);
						cha.setIsImmobilized(true);
						cha.getAI().setIntention(CtrlIntention.IDLE);
						skill.getEffects(frintezza, cha);
						cha.startAbnormalEffect(AbnormalEffect.DANCE_STUNNED);
						cha.sendPacket(SystemMessage.getSystemMessage(SystemMessageId.YOU_FEEL_S1_EFFECT).addSkillName(5008, 5));
					}
				}
				startQuestTimer("stop_effect", 25000L, frintezza, null, false);
			}
		}
		else if (event.equalsIgnoreCase("stop_effect"))
		{
			for (Creature cha : _Zone.getCharactersInside())
			{
				if (cha instanceof Player)
				{
					cha.stopAbnormalEffect(AbnormalEffect.DANCE_STUNNED);
					cha.stopAbnormalEffect(AbnormalEffect.FLOATING_ROOT);
					cha.enableAllSkills();
					cha.setIsImmobilized(false);
					cha.setIsParalyzed(false);
				}
			}
			_Abnormal = 0;
		}
		else if (event.equalsIgnoreCase("attack_stop"))
		{
			cancelQuestTimers("skill01");
			cancelQuestTimers("skill02");
			cancelQuestTimers("skill03");
			cancelQuestTimers("songs_play");
			cancelQuestTimers("songs_effect");
			
			if (frintezza != null)
				_Zone.broadcastPacket(new MagicSkillCanceld(frintezza.getObjectId()));
		}
		else if (event.equalsIgnoreCase("check_hp"))
		{
			if (npc != null && npc.isDead())
			{
				if (_DeathHandled == 0)
				{
					_DeathHandled = 1;
					_OnMorph = 1;
					_Zone.broadcastPacket(new PlaySound(1, "BS01_D", npc));
					
					startQuestTimer("attack_stop", 0L, frintezza, null, false);
					startQuestTimer("stop_pc", 0L, npc, null, false);
					startQuestTimer("stop_npc", 0L, npc, null, false);
					startQuestTimer("morph_16", 0L, npc, null, false);
				}
			}
			else if (_DeathHandled == 0)
			{
				_CheckDie += 10;
				if (_CheckDie < 3000)
					startQuestTimer("check_hp", 10L, npc, null, false);
				else
				{
					_OnCheck = 0;
					_CheckDie = 0;
				}
			}
		}
		else if (event.equalsIgnoreCase("skill01"))
		{
			if ((weakScarlet != null) && (!weakScarlet.isDead()) && (_SecondMorph == 0) && (_ThirdMorph == 0) && (_OnMorph == 0))
			{
				int i = Rnd.get(0, 1);
				L2Skill skill1 = SkillTable.getInstance().getInfo(_skill[i][0], _skill[i][1]);
				if (skill1 != null)
				{
					weakScarlet.stopMove(null);
					weakScarlet.doCast(skill1);
				}
				startQuestTimer("skill01", _skill[i][2] + 5000 + Rnd.get(10000), weakScarlet, null, false);
			}
		}
		else if (event.equalsIgnoreCase("skill02"))
		{
			if ((weakScarlet != null) && (!weakScarlet.isDead()) && (_SecondMorph == 1) && (_ThirdMorph == 0) && (_OnMorph == 0))
			{
				int i = 0;
				if (_Abnormal == 0)
					i = Rnd.get(2, 5);
				else
					i = Rnd.get(2, 4);
				
				L2Skill skill2 = SkillTable.getInstance().getInfo(_skill[i][0], _skill[i][1]);
				if (skill2 != null)
				{
					weakScarlet.stopMove(null);
					weakScarlet.doCast(skill2);
				}
				startQuestTimer("skill02", _skill[i][2] + 5000 + Rnd.get(10000), weakScarlet, null, false);
				if (i == 5)
					_Abnormal = 1;
				startQuestTimer("float_effect", 4000L, weakScarlet, null, false);
			}
		}
		else if (event.equalsIgnoreCase("skill03"))
		{
			if ((strongScarlet != null) && (!strongScarlet.isDead()) && (_SecondMorph == 1) && (_ThirdMorph == 1) && (_OnMorph == 0))
			{
				int i;
				if (_Abnormal == 0)
					i = Rnd.get(6, 10);
				else
					i = Rnd.get(6, 9);
				
				L2Skill skill3 = SkillTable.getInstance().getInfo(_skill[i][0], _skill[i][1]);
				if (skill3 != null)
				{
					strongScarlet.stopMove(null);
					strongScarlet.doCast(skill3);
				}
				startQuestTimer("skill03", _skill[i][2] + 5000 + Rnd.get(10000), strongScarlet, null, false);
				if (i == 10)
				{
					_Abnormal = 1;
					startQuestTimer("float_effect", 3000L, strongScarlet, null, false);
				}
			}
		}
		else if (event.equalsIgnoreCase("float_effect"))
		{
			if (npc != null && npc.isCastingNow())
			{
				startQuestTimer("float_effect", 500L, npc, null, false);
			}
			else
			{
				for (Creature cha : _Zone.getCharactersInside())
				{
					if (cha instanceof Player && cha.getFirstEffect(5016) != null)
					{
						cha.abortAttack();
						cha.abortCast();
						cha.disableAllSkills();
						cha.stopMove(null);
						cha.setIsParalyzed(true);
						cha.setIsImmobilized(true);
						cha.getAI().setIntention(CtrlIntention.IDLE);
						cha.startAbnormalEffect(AbnormalEffect.FLOATING_ROOT);
					}
				}
				startQuestTimer("stop_effect", 25000L, npc, null, false);
			}
		}
		else if (event.equalsIgnoreCase("action"))
		{
			if (npc != null)
				_Zone.broadcastPacket(new SocialAction(npc, 1));
		}
		else if (event.equalsIgnoreCase("bomber"))
		{
			_Bomber = 0;
		}
		else if (event.equalsIgnoreCase("room_final"))
		{
			if (npc != null)
				_Zone.broadcastPacket(new NpcSay(npc.getObjectId(), 1, npc.getNpcId(), "Exceeded his time limit, challenge failed!"));
			else
				announceGlobal("Frintezza challenge failed!");
			
			resetInstance(npc);
		}
		else if (event.equalsIgnoreCase("frintezza_despawn"))
		{
			long temp = System.currentTimeMillis() - _LastAction;
			if (temp > 900000L)
			{
				resetInstance(npc);
			}
		}
		else if (event.equalsIgnoreCase("minions_despawn"))
		{
			for (Attackable mob : Minions)
			{
				if (mob != null)
					mob.deleteMe();
			}
			Minions.clear();
		}
		else if (event.equalsIgnoreCase("spawn_minion"))
		{
			if ((npc != null) && (!npc.isDead()) && (frintezza != null) && (!frintezza.isDead()))
			{
				Minions.removeIf(m -> m == null || m.isDead());
				if (Minions.size() < 16)
				{
					Npc mob = addSpawn(npc.getNpcId() + 2, npc.getX(), npc.getY(), npc.getZ(), npc.getHeading(), false, 0L, false);
					((Attackable) mob).setIsRaidMinion(true);
					Minions.add((Attackable) mob);
					startQuestTimer("action", 200L, mob, null, false);
				}
				startQuestTimer("spawn_minion", 18000L, npc, null, false);
			}
		}
		else if (event.equalsIgnoreCase("spawn_cubes"))
		{
			addSpawn(CUBE, 174232, -88020, -5110, 16384, false, 900000L, false);
		}
		else if (event.equalsIgnoreCase("frintezza_unlock"))
		{
			GrandBossManager.getInstance().setBossStatus(FRINTEZZA, DORMANT);
		}
		return super.onAdvEvent(event, npc, player);
	}
	
	@Override
	public String onTalk(Npc npc, Player player)
	{
		if (npc.getNpcId() == CUBE)
		{
			int x = 150037 + Rnd.get(500);
			int y = -57720 + Rnd.get(500);
			player.teleToLocation(x, y, -2976, 0);
			return null;
		}
		
		int status = GrandBossManager.getInstance().getBossStatus(FRINTEZZA);
		
		if (status == DEAD)
		{
			return """
				<html><body>The Frintezza event has ended.<br>
				Wait for the next respawn time.</body></html>
				""";
		}
		
		if (player.getInventory().getItemByItemId(Config.QUEST_FRINTEZZA) == null)
		{
			return "<html><body>You do not have the Frintezza's Magic Force Field Removal Key.</body></html>";
		}
		
		player.destroyItemByItemId("Quest", Config.QUEST_FRINTEZZA, 1, player, true);
		
		if (status == DORMANT)
		{
			cancelRoom1SpawnTimers();
			cancelRoom2SpawnTimers();
			cancelQuestTimers("room_final");
			cancelQuestTimers("frintezza_despawn");
			cancelQuestTimers("monitor_activity");
			
			resetRoomState();
			closeAllDoors();
			
			GrandBossManager.getInstance().setBossStatus(FRINTEZZA, WAITING);
			
			startQuestTimer("room1_spawn", 5000, npc, null, false);
			startQuestTimer("room_final", 3600000, null, null, false);
			startQuestTimer("frintezza_despawn", 60000, null, null, true);
			startQuestTimer("monitor_activity", 60000L, npc, null, false);
			
			announceGlobal("The Imperial Tomb barrier has been breached! Frintezza is under attack!");
		}
		
		_LastAction = System.currentTimeMillis();
		
		synchronized (_PlayersInside)
		{
			if (_PlayersInside.size() > 200)
			{
				return "<html><body>The instance is full (Max 200 players).</body></html>";
			}
			_PlayersInside.add(player);
		}
		
		_Zone.allowPlayerEntry(player, 300);
		
		int x, y, z;
		if (status == FIGHTING)
		{
			x = 174240;
			y = -88020;
			z = -5110;
		}
		else
		{
			x = _invadeLoc[_LocCycle][0];
			y = _invadeLoc[_LocCycle][1];
			z = _invadeLoc[_LocCycle][2];
			
			_LocCycle++;
			if (_LocCycle >= 6)
				_LocCycle = 1;
		}
		
		player.teleToLocation(x + Rnd.get(50), y + Rnd.get(50), z, 0);
		
		notifyInvasion(player);
		
		return null;
	}
	
	private static void notifyInvasion(Player invader)
	{
		String clanName = (invader.getClan() != null) ? invader.getClan().getName() : "No Clan";
		String msg = "INTRUDER ALERT: " + invader.getName() + " from clan [" + clanName + "] has entered the instance!";
		
		for (Player inside : _PlayersInside)
		{
			if (inside != null && inside.isOnline() && !inside.equals(invader))
			{
				inside.sendMessage(msg);
			}
		}
	}
	
	@Override
	public String onAttack(Npc npc, Player attacker, int damage, boolean isPet, L2Skill skill)
	{
		_LastAction = System.currentTimeMillis();
		if (npc.getNpcId() == FRINTEZZA)
		{
			npc.setCurrentHpMp(npc.getMaxHp(), 0.0D);
			return null;
		}
		if ((npc.getNpcId() == SCARLET1) && (_SecondMorph == 0) && (_ThirdMorph == 0) && (_OnMorph == 0) && (npc.getCurrentHp() < npc.getMaxHp() * 0.75D) && (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) == FIGHTING))
		{
			startQuestTimer("attack_stop", 0L, frintezza, null, false);
			_SecondMorph = 1;
			_OnMorph = 1;
			
			startQuestTimer("stop_pc", 1000L, npc, null, false);
			startQuestTimer("stop_npc", 1000L, npc, null, false);
			startQuestTimer("morph_01", 1100L, npc, null, false);
		}
		else if ((npc.getNpcId() == SCARLET1) && (_SecondMorph == 1) && (_ThirdMorph == 0) && (_OnMorph == 0) && (npc.getCurrentHp() < npc.getMaxHp() * 0.5D) && (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) == FIGHTING))
		{
			startQuestTimer("attack_stop", 0L, frintezza, null, false);
			_ThirdMorph = 1;
			_OnMorph = 1;
			
			startQuestTimer("stop_pc", 2000L, npc, null, false);
			startQuestTimer("stop_npc", 2000L, npc, null, false);
			startQuestTimer("morph_05a", 2000L, npc, null, false);
			startQuestTimer("morph_05", 2100L, npc, null, false);
		}
		else if ((npc.getNpcId() == SCARLET2) && (_SecondMorph == 1) && (_ThirdMorph == 1) && (_OnCheck == 0) && (damage >= npc.getCurrentHp()) && (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) == FIGHTING))
		{
			_OnCheck = 1;
			startQuestTimer("check_hp", 0L, npc, null, false);
		}
		else if (((npc.getNpcId() == 29050) || (npc.getNpcId() == 29051)) && (_Bomber == 0))
		{
			if (npc.getCurrentHp() < npc.getMaxHp() * 0.1D)
			{
				if (Rnd.get(100) < 30)
				{
					_Bomber = 1;
					startQuestTimer("bomber", 3000L, npc, null, false);
					
					L2Skill sk = SkillTable.getInstance().getInfo(5011, 1);
					if (sk != null)
					{
						npc.doCast(sk);
					}
				}
			}
		}
		return super.onAttack(npc, attacker, damage, isPet, skill);
	}
	
	@Override
	public String onKill(Npc npc, Player killer, boolean isPet)
	{
		if (npc.getNpcId() == SCARLET2)
		{
			if (_DeathHandled == 0)
			{
				_DeathHandled = 1;
				_OnMorph = 1;
				_Zone.broadcastPacket(new PlaySound(1, "BS01_D", npc));
				
				startQuestTimer("attack_stop", 0L, frintezza, null, false);
				startQuestTimer("stop_pc", 0L, npc, null, false);
				startQuestTimer("stop_npc", 0L, npc, null, false);
				startQuestTimer("morph_16", 0L, npc, null, false);
			}
			
			announceGlobal("Scarlet van Halisha has fallen! Looting phase started (5 minutes).");
			
			GrandBossManager._announce = false;
			GrandBossManager.getInstance().setBossStatus(FRINTEZZA, DEAD);
			
			long respawnTime;
			if (Config.FRINTEZZA_CUSTOM_SPAWN_ENABLED && Config.FindNext(Config.FRINTEZZA_CUSTOM_SPAWN_TIMES) != null)
			{
				respawnTime = Config.FindNext(Config.FRINTEZZA_CUSTOM_SPAWN_TIMES).getTimeInMillis() - System.currentTimeMillis();
			}
			else
			{
				respawnTime = Config.SPAWN_INTERVAL_FRINTEZZA + Rnd.get(-Config.RANDOM_SPAWN_TIME_FRINTEZZA, Config.RANDOM_SPAWN_TIME_FRINTEZZA);
				respawnTime *= 3600000L;
			}
			
			cancelRoom1SpawnTimers();
			cancelRoom2SpawnTimers();
			cancelQuestTimers("spawn_minion");
			cancelQuestTimers("frintezza_despawn");
			cancelQuestTimers("monitor_activity");
			cancelQuestTimers("loc_check");
			cancelQuestTimers("room_final");
			cancelQuestTimers("check_hp");
			resetRoomState();
			
			startQuestTimer("stop_effect", 0L, npc, null, false);
			startQuestTimer("close", 0L, null, null, false);
			
			startQuestTimer("rooms_del", 300000L, npc, null, false);
			startQuestTimer("minions_despawn", 300000L, null, null, false);
			startQuestTimer("clean", 300000L, null, null, false);
			
			startQuestTimer("frintezza_unlock", respawnTime, null, null, false);
			
			StatsSet info = GrandBossManager.getInstance().getStatsSet(FRINTEZZA);
			info.set("respawn_time", System.currentTimeMillis() + respawnTime);
			GrandBossManager.getInstance().setStatsSet(FRINTEZZA, info);
		}
		else if (npc.getNpcId() == 29048 || npc.getNpcId() == 29049)
		{
			cancelQuestTimer("spawn_minion", npc, null);
		}
		else if (npc.getNpcId() == 29050 || npc.getNpcId() == 29051)
		{
			Minions.remove(npc);
		}
		else if (_Room1CentralMobs.remove(npc.getObjectId()))
		{
			_Room1CentralKilled.incrementAndGet();
			checkRoom1CentralWaveCleared();
		}
		else if (npc.getNpcId() == ROOM1_ALARM_DEVICE_ID)
		{
			if (_Room1AlarmDevices.remove(npc.getObjectId()))
			{
				int killed = _KillHallAlarmDevice.incrementAndGet();
				if (killed >= ROOM1_ALARM_DEVICE_COUNT && _Room1ExitOpened.compareAndSet(false, true))
				{
					_Zone.broadcastPacket(new NpcSay(npc.getObjectId(), Say2.SHOUT, npc.getNpcId(), "Alarms destroyed! The path is clear!"));
					announceGlobal("The Hall Alarms have been destroyed! The challengers advance!");
					startQuestTimer("room1_del", 100L, npc, null, false);
					startQuestTimer("room2_spawn", 100L, npc, null, false);
					openDoor(ROOM1_EXIT_DOOR);
					openDoor(ROOM2_ENTRY_DOOR);
				}
			}
		}
		else if (npc.getNpcId() == ROOM2_CHOIR_PLAYER_ID)
		{
			if (_Room2ChoirPlayers.remove(npc.getObjectId()))
			{
				int killed = _KillDarkChoirPlayer.incrementAndGet();
				if (killed >= ROOM2_CHOIR_PLAYER_REQUIRED && _Room2Wave2Opened.compareAndSet(false, true))
				{
					closeDoor(ROOM1_EXIT_DOOR);
					closeDoor(ROOM2_ENTRY_DOOR);
					for (int i = 25150061; i <= 25150070; i++)
						openDoor(i);
					startQuestTimer("room2_spawn2", 1000L, npc, null, false);
				}
			}
		}
		else if (npc.getNpcId() == ROOM2_CHOIR_CAPTAIN_ID)
		{
			if (_Room2ChoirCaptains.remove(npc.getObjectId()))
			{
				int killed = _KillDarkChoirCaptain.incrementAndGet();
				if (killed >= ROOM2_CHOIR_CAPTAIN_REQUIRED && _Room2ExitOpened.compareAndSet(false, true))
				{
					startQuestTimer("room2_del", 100L, npc, null, false);
					openDoor(ROOM2_EXIT_DOOR);
					openDoor(BOSS_ENTRY_DOOR);
					
					announceGlobal("The Dark Choir Captains have fallen! Frintezza awaits!");
					
					startQuestTimer("waiting", Config.WAIT_TIME_FRINTEZZA, npc, null, false);
					if (GrandBossManager.getInstance().getBossStatus(FRINTEZZA) == WAITING)
					{
						GrandBossManager._announce = true;
						ThreadPool.schedule(() -> waiter(Config.WAIT_TIME_FRINTEZZA), 1);
					}
					cancelQuestTimers("room_final");
				}
			}
		}
		return super.onKill(npc, killer, isPet);
	}
	
	private void spawnRoom1Range(int startIndex, int endIndex, boolean isCentral)
	{
		for (int i = startIndex; i <= endIndex; i++)
		{
			Npc mob = addSpawn(_mobLoc[i][0], _mobLoc[i][1], _mobLoc[i][2], _mobLoc[i][3], _mobLoc[i][4], false, 0L, false);
			if (mob == null)
				continue;
			
			_Room1Mobs.add(mob);
			if (isCentral)
			{
				_Room1CentralMobs.add(mob.getObjectId());
				_Room1CentralTotal.incrementAndGet();
			}
			else if (mob.getNpcId() == ROOM1_ALARM_DEVICE_ID)
			{
				_Room1AlarmDevices.add(mob.getObjectId());
			}
		}
	}
	
	private static void checkRoom1CentralWaveCleared()
	{
		if (_Room1SpawnComplete.get() && _Room1CentralMobs.isEmpty() && _Room1GatesOpened.compareAndSet(false, true))
		{
			for (int doorId : ROOM1_INNER_DOORS)
				openDoor(doorId);
			closeDoor(ROOM1_EXIT_DOOR);
			_Zone.broadcastPacket(new CreatureSay(0, Say2.SHOUT, "Hall Alarm Device", "The central hall has been cleared! The side corridors are now open!"));
		}
	}
	
	private void spawnRoom2Range(int startIndex, int endIndex)
	{
		for (int i = startIndex; i <= endIndex; i++)
		{
			Npc mob = addSpawn(_mobLoc[i][0], _mobLoc[i][1], _mobLoc[i][2], _mobLoc[i][3], _mobLoc[i][4], false, 0L, false);
			if (mob == null)
				continue;
			
			_Room2Mobs.add(mob);
			if (mob.getNpcId() == ROOM2_CHOIR_PLAYER_ID)
			{
				_Room2ChoirPlayers.add(mob.getObjectId());
			}
			else if (mob.getNpcId() == ROOM2_CHOIR_CAPTAIN_ID)
			{
				_Room2ChoirCaptains.add(mob.getObjectId());
			}
		}
	}
	
	private static void resetRoomState()
	{
		_KillHallAlarmDevice.set(0);
		_Room1CentralKilled.set(0);
		_Room1CentralTotal.set(0);
		_Room1SpawnComplete.set(false);
		_Room1GatesOpened.set(false);
		_Room1ExitOpened.set(false);
		_Room1CentralMobs.clear();
		_Room1AlarmDevices.clear();
		
		_KillDarkChoirPlayer.set(0);
		_KillDarkChoirCaptain.set(0);
		_Room2Wave2Opened.set(false);
		_Room2ExitOpened.set(false);
		_Room2ChoirPlayers.clear();
		_Room2ChoirCaptains.clear();
	}
	
	private void cancelRoom1SpawnTimers()
	{
		cancelQuestTimers("room1_spawn");
		cancelQuestTimers("room1_spawn2");
		cancelQuestTimers("room1_spawn3");
		cancelQuestTimers("room1_spawn4");
	}
	
	private void cancelRoom2SpawnTimers()
	{
		cancelQuestTimers("room2_spawn");
		cancelQuestTimers("room2_spawn2");
	}
	
	private static void closeAllDoors()
	{
		for (int doorId : ROOM1_INNER_DOORS)
			closeDoor(doorId);
		for (int i = 25150061; i <= 25150070; i++)
			closeDoor(i);
		closeDoor(ROOM1_EXIT_DOOR);
		closeDoor(ROOM2_ENTRY_DOOR);
		closeDoor(ROOM2_EXIT_DOOR);
		closeDoor(BOSS_ENTRY_DOOR);
	}
	
	private static void openDoor(int doorId)
	{
		var door = DoorTable.getInstance().getDoor(doorId);
		if (door != null)
			door.openMe();
	}
	
	private static void closeDoor(int doorId)
	{
		var door = DoorTable.getInstance().getDoor(doorId);
		if (door != null)
			door.closeMe();
	}
	
	private void resetInstance(Npc npc)
	{
		GrandBossManager._announce = false;
		
		for (String timer : new String[]
		{
			"room1_spawn", "room1_spawn2", "room1_spawn3", "room1_spawn4",
			"room2_spawn", "room2_spawn2", "room1_del", "room2_del", "rooms_del", "minions_despawn", "clean",
			"waiting", "loc_check", "room_final", "spawn_minion", "monitor_activity", "frintezza_despawn",
			"attack_stop", "songs_play", "songs_effect", "stop_effect", "float_effect",
			"skill01", "skill02", "skill03", "check_hp", "bomber", "action", "spawn_cubes",
			"camera_1", "camera_2", "camera_2b", "camera_3", "camera_4", "camera_5", "camera_5b",
			"camera_6", "camera_7", "camera_8", "camera_9", "camera_9b", "camera_9c", "camera_10",
			"camera_11", "camera_12", "camera_13", "camera_14", "camera_16", "camera_17",
			"camera_18", "camera_18b", "camera_19", "camera_19b", "camera_20", "camera_21", "camera_22", "camera_23",
			"morph_01", "morph_02", "morph_03", "morph_04", "morph_05a", "morph_05", "morph_06",
			"morph_07", "morph_08", "morph_09", "morph_10", "morph_11", "morph_12", "morph_13",
			"morph_14", "morph_15", "morph_16", "morph_17", "morph_17b", "morph_18", "morph_19", "morph_20", "morph_end"
		})
		{
			cancelQuestTimers(timer);
		}
		
		for (Creature cha : _Zone.getCharactersInside())
		{
			if (cha instanceof Player)
			{
				cha.stopAbnormalEffect(AbnormalEffect.DANCE_STUNNED);
				cha.stopAbnormalEffect(AbnormalEffect.FLOATING_ROOT);
				cha.enableAllSkills();
				cha.setIsImmobilized(false);
				cha.setIsParalyzed(false);
			}
		}
		_Abnormal = 0;
		
		_Zone.oustAllPlayers();
		
		closeAllDoors();
		resetRoomState();
		startQuestTimer("room1_del", 0L, npc, null, false);
		startQuestTimer("room2_del", 0L, npc, null, false);
		startQuestTimer("rooms_del", 0L, npc, null, false);
		startQuestTimer("minions_despawn", 0L, npc, null, false);
		startQuestTimer("clean", 100L, npc, null, false);
		
		GrandBossManager.getInstance().setBossStatus(FRINTEZZA, DORMANT);
	}
	
	public static void waiter(long interval)
	{
		long startWaiterTime = System.currentTimeMillis();
		int seconds = (int) (interval / 1000);
		while (startWaiterTime + interval > System.currentTimeMillis() && GrandBossManager._announce)
		{
			seconds--;
			
			switch (seconds)
			{
				case 3600 -> announceGlobal("Spawn Frintezza in " + seconds / 60 / 60 + " hour(s)!");
				case 1799 -> announceGlobal("Spawn Frintezza in 30 minute(s) !");
				case 599 -> announceGlobal("Spawn Frintezza in 10 minute(s) !");
				case 299 -> announceGlobal("Spawn Frintezza in 5 minute(s) !");
				case 1500, 1200, 900, 540, 480, 420, 360, 240, 180, 120, 60 -> announceGlobal("Spawn Frintezza in " + seconds / 60 + " minute(s) !");
				case 30, 15 -> announceGlobal("Spawn Frintezza in " + seconds + " second(s) !");
				case 6, 5, 4, 3, 2 -> announceGlobal("Spawn Frintezza in " + (seconds - 1) + " second(s) !");
				case 1 -> {
					if (GrandBossManager._announce)
						announceGlobal("Frintezza Is alive!");
					GrandBossManager._announce = false;
				}
			}
			
			long startOneSecondWaiterStartTime = System.currentTimeMillis();
			
			while (startOneSecondWaiterStartTime + 1000 > System.currentTimeMillis())
			{
				try
				{
					Thread.sleep(1);
				}
				catch (InterruptedException ie)
				{
					// Ignored
				}
			}
		}
	}
}