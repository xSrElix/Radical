package phantom;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.l2jmega.Config;
import com.l2jmega.commons.random.Rnd;
import com.l2jmega.gameserver.data.SkillTable;
import com.l2jmega.gameserver.data.cache.CrestCache;
import com.l2jmega.gameserver.data.cache.CrestCache.CrestType;
import com.l2jmega.gameserver.data.sql.ClanTable;
import com.l2jmega.gameserver.idfactory.IdFactory;
import com.l2jmega.gameserver.model.L2Skill;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.model.pledge.Clan;
import com.l2jmega.gameserver.model.pledge.ClanMember;
import com.l2jmega.gameserver.network.serverpackets.PledgeShowMemberListUpdate;

/**
 * Manages real persistent clans and alliances for Phantom players without affecting real player clans.
 */
public final class PhantomClanManager
{
	private static final Logger _log = Logger.getLogger(PhantomClanManager.class.getName());
	private static final PhantomClanManager _instance = new PhantomClanManager();
	
	private static final int SKILL_SEAL_OF_RULER = 246;
	private static final int SKILL_BUILD_HEADQUARTERS = 247;
	
	private final Set<Integer> _phantomClanIds = ConcurrentHashMap.newKeySet();
	private final Map<Integer, PhantomOld> _clanLeaders = new ConcurrentHashMap<>();
	private final Map<Integer, Set<Integer>> _onlineClanMembers = new ConcurrentHashMap<>();
	private volatile boolean _initialized = false;
	
	public static PhantomClanManager getInstance()
	{
		return _instance;
	}
	
	private PhantomClanManager()
	{
	}
	
	public synchronized void init()
	{
		if (!Config.ENABLE_PHANTOM_CLANS || _initialized)
			return;
		
		_phantomClanIds.clear();
		_clanLeaders.clear();
		_onlineClanMembers.clear();
		
		final List<Clan> managedClans = new ArrayList<>();
		for (String rawName : Config.PHANTOM_CLAN_NAMES)
		{
			if (rawName == null || rawName.isEmpty() || rawName.length() < 2 || rawName.length() > 16)
				continue;
			
			Clan clan = ClanTable.getInstance().getClanByName(rawName);
			if (clan == null)
			{
				clan = createSafePhantomClan(rawName);
				if (clan == null)
					continue;
			}
			
			if (clan.getLevel() < Config.PHANTOM_CLAN_INITIAL_LEVEL)
				clan.changeLevel(Config.PHANTOM_CLAN_INITIAL_LEVEL);
			
			_phantomClanIds.add(clan.getClanId());
			_onlineClanMembers.computeIfAbsent(clan.getClanId(), k -> ConcurrentHashMap.newKeySet());
			managedClans.add(clan);
		}
		
		applyConfiguredAlliances();
		if (Config.PHANTOM_CLAN_ENABLE_CRESTS)
			applyConfiguredCrests(managedClans);
		_initialized = true;
		if (Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][Clan] " + managedClans.size() + " clans reais inicializados.");
	}
	
	private Clan createSafePhantomClan(String clanName)
	{
		try
		{
			final int clanId = IdFactory.getInstance().getNextId();
			final Clan clan = new Clan(clanId, clanName);
			clan.setLevel(Config.PHANTOM_CLAN_INITIAL_LEVEL);
			clan.store();
			ClanTable.getInstance().registerClan(clan);
			return clan;
		}
		catch (Exception e)
		{
			_log.log(Level.WARNING, "PhantomClanManager: failed to create phantom clan '" + clanName + "'.", e);
			return null;
		}
	}
	
	private void applyConfiguredAlliances()
	{
		final String cfg = Config.PHANTOM_CLAN_ALLIANCES;
		if (cfg == null || cfg.isEmpty())
			return;
		
		for (String group : cfg.split(";"))
		{
			final String[] parts = group.split(":");
			if (parts.length != 2)
				continue;
			
			final String allyName = parts[0].trim();
			if (allyName.isEmpty())
				continue;
			
			int allyId = 0;
			final List<Clan> allyClans = new ArrayList<>();
			for (String clanName : parts[1].split(","))
			{
				final Clan clan = ClanTable.getInstance().getClanByName(clanName.trim());
				if (clan == null || !isPhantomClan(clan.getClanId()))
					continue;
				if (allyId == 0)
					allyId = clan.getAllyId() != 0 ? clan.getAllyId() : clan.getClanId();
				allyClans.add(clan);
			}
			
			if (allyId == 0 || allyClans.isEmpty())
				continue;
			
			for (Clan clan : allyClans)
			{
				if (clan.getAllyId() != allyId || !allyName.equals(clan.getAllyName()))
				{
					clan.setAllyId(allyId);
					clan.setAllyName(allyName);
					clan.updateClanInDB();
				}
			}
		}
	}
	
	/**
	 * Assigns distinct pledge and alliance crests (auto-generating valid DDS crests from the
	 * existing template in CrestCache if fewer files exist than phantom clans/alliances).
	 */
	private void applyConfiguredCrests(List<Clan> managedClans)
	{
		if (managedClans.isEmpty())
			return;
		
		final List<Integer> pledgeCrests = CrestCache.getInstance().getCrestIdsByType(CrestType.PLEDGE);
		final List<Integer> allyCrests = CrestCache.getInstance().getCrestIdsByType(CrestType.ALLY);
		if (pledgeCrests.isEmpty() && allyCrests.isEmpty())
			return;
		
		final byte[] pledgeTemplate = !pledgeCrests.isEmpty() ? CrestCache.getInstance().getCrest(CrestType.PLEDGE, pledgeCrests.get(0)) : null;
		final byte[] allyTemplate = !allyCrests.isEmpty() ? CrestCache.getInstance().getCrest(CrestType.ALLY, allyCrests.get(0)) : null;
		
		// Distinct RGB565 palettes for auto-generated DDS crests (offset 128 is pixel block start in DXT1 DDS)
		final int[][] colors = {
			{ 0xF8, 0x00 }, // Red
			{ 0x07, 0xE0 }, // Green
			{ 0x00, 0x1F }, // Blue
			{ 0xFF, 0xE0 }, // Yellow
			{ 0xF8, 0x1F }, // Magenta
			{ 0x07, 0xFF }  // Cyan
		};
		
		int assignedClans = 0;
		for (int i = 0; i < managedClans.size(); i++)
		{
			final Clan clan = managedClans.get(i);
			boolean changed = false;
			if (pledgeTemplate != null)
			{
				final int desiredId = (i < pledgeCrests.size()) ? pledgeCrests.get(i) : (268900000 + i + 1);
				if (CrestCache.getInstance().getCrest(CrestType.PLEDGE, desiredId) == null)
				{
					final byte[] copy = buildTintedDds(pledgeTemplate, colors[i % colors.length]);
					CrestCache.getInstance().saveCrest(CrestType.PLEDGE, desiredId, copy);
				}
				if (clan.getCrestId() != desiredId)
				{
					clan.setCrestId(desiredId);
					changed = true;
				}
			}
			if (allyTemplate != null && clan.getAllyId() > 0)
			{
				final int desiredAllyCrestId = 268950000 + (clan.getAllyId() % 10000);
				if (CrestCache.getInstance().getCrest(CrestType.ALLY, desiredAllyCrestId) == null)
				{
					final byte[] copy = buildTintedDds(allyTemplate, colors[(i + 2) % colors.length]);
					CrestCache.getInstance().saveCrest(CrestType.ALLY, desiredAllyCrestId, copy);
				}
				if (clan.getAllyCrestId() != desiredAllyCrestId)
				{
					clan.setAllyCrestId(desiredAllyCrestId);
					changed = true;
				}
			}
			if (changed)
			{
				clan.updateClanInDB();
				assignedClans++;
			}
		}
		if (assignedClans > 0 && Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][Clan] Crests distintas aplicadas em " + assignedClans + " clans/aliancas.");
	}
	
	private static byte[] buildTintedDds(byte[] template, int[] rgb565)
	{
		final byte[] data = template.clone();
		// Update DXT1 8-byte color endpoints starting at DDS pixel offset 128
		for (int pos = 128; pos + 7 < data.length; pos += 8)
		{
			data[pos] = (byte) rgb565[1];
			data[pos + 1] = (byte) rgb565[0];
			data[pos + 2] = (byte) (rgb565[1] ^ 0x3F);
			data[pos + 3] = (byte) (rgb565[0] ^ 0x18);
		}
		return data;
	}
	
	public boolean isPhantomClan(int clanId)
	{
		return clanId > 0 && _phantomClanIds.contains(clanId);
	}
	
	public List<Clan> getPhantomClans()
	{
		if (_phantomClanIds.isEmpty())
			return Collections.emptyList();
		final List<Clan> result = new ArrayList<>();
		for (int clanId : _phantomClanIds)
		{
			final Clan clan = ClanTable.getInstance().getClan(clanId);
			if (clan != null)
				result.add(clan);
		}
		return result;
	}
	
	public Set<Integer> getOnlineMembers(int clanId)
	{
		return _onlineClanMembers.getOrDefault(clanId, Collections.emptySet());
	}
	
	public PhantomOld getClanLeader(int clanId)
	{
		final PhantomOld leader = _clanLeaders.get(clanId);
		return (leader != null && leader.isOnline() && !leader.isDead()) ? leader : null;
	}
	
	/**
	 * Assigns a newly spawned Phantom to a real phantom clan based on config chance and capacity.
	 * The first active member of a clan becomes its acting leader and receives Seal of Ruler (246)
	 * and Build Headquarters (247).
	 */
	public void assignClanOnSpawn(PhantomOld phantom)
	{
		if (!Config.ENABLE_PHANTOM_CLANS || phantom == null || _phantomClanIds.isEmpty())
			return;
		if (phantom.getClan() != null)
			return;
		if (Rnd.get(100) >= Config.PHANTOM_CLAN_JOIN_CHANCE)
			return;
		
		final List<Clan> candidates = new ArrayList<>();
		for (Clan clan : getPhantomClans())
		{
			final Set<Integer> online = _onlineClanMembers.computeIfAbsent(clan.getClanId(), k -> ConcurrentHashMap.newKeySet());
			if (online.size() < Config.PHANTOM_CLAN_MAX_MEMBERS)
				candidates.add(clan);
		}
		if (candidates.isEmpty())
			return;
		
		final Clan chosen = candidates.get(Rnd.get(candidates.size()));
		attachPhantomToClan(phantom, chosen);
	}
	
	/**
	 * Assigns a Phantom to a specific managed clan (used to keep PartyZone L2Parties cohesive by clan).
	 */
	public void assignSpecificClan(PhantomOld phantom, Clan clan)
	{
		if (!Config.ENABLE_PHANTOM_CLANS || phantom == null || clan == null || !isPhantomClan(clan.getClanId()))
			return;
		if (phantom.getClan() != null)
			return;
		attachPhantomToClan(phantom, clan);
	}
	
	private void attachPhantomToClan(PhantomOld phantom, Clan clan)
	{
		final int clanId = clan.getClanId();
		final ClanMember member = new ClanMember(clan, phantom);
		member.setPlayerInstance(phantom);
		
		final Set<Integer> online = _onlineClanMembers.computeIfAbsent(clanId, k -> ConcurrentHashMap.newKeySet());
		online.add(phantom.getObjectId());
		
		final boolean becomeLeader;
		final PhantomOld currentLeader = _clanLeaders.get(clanId);
		if (currentLeader == null || !currentLeader.isOnline())
		{
			_clanLeaders.put(clanId, phantom);
			clan.setLeader(member);
			becomeLeader = true;
		}
		else
		{
			becomeLeader = false;
		}
		
		phantom.setClan(clan);
		phantom.setPledgeClass(ClanMember.calculatePledgeClass(phantom));
		if (becomeLeader)
		{
			phantom.setClanPrivileges(Clan.CP_ALL);
			grantLeaderSiegeSkills(phantom);
		}
		
		clan.addClanMember(phantom);
		clan.broadcastToOtherOnlineMembers(new PledgeShowMemberListUpdate(phantom), phantom);
		phantom.broadcastUserInfo();
	}
	
	/**
	 * Ensures Phantom clan leaders always have Seal of Ruler (246) and Build Headquarters (247)
	 * so they can effectively cast on castle artifacts and place Siege Flags when enabled.
	 */
	public void grantLeaderSiegeSkills(PhantomOld leader)
	{
		if (leader == null)
			return;
		final L2Skill sealOfRuler = SkillTable.getInstance().getInfo(SKILL_SEAL_OF_RULER, 1);
		if (sealOfRuler != null && leader.getSkill(SKILL_SEAL_OF_RULER) == null)
			leader.addSkill(sealOfRuler, false);
		
		final L2Skill siegeFlag = SkillTable.getInstance().getInfo(SKILL_BUILD_HEADQUARTERS, 1);
		if (siegeFlag != null && leader.getSkill(SKILL_BUILD_HEADQUARTERS) == null)
			leader.addSkill(siegeFlag, false);
		
		leader.sendSkillList();
	}
	
	/**
	 * Safely removes transient online references when a Phantom despawns.
	 */
	public void onPhantomDespawn(PhantomOld phantom)
	{
		if (phantom == null)
			return;
		final Clan clan = phantom.getClan();
		if (clan == null)
			return;
		
		final int clanId = clan.getClanId();
		final Set<Integer> online = _onlineClanMembers.get(clanId);
		if (online != null)
			online.remove(phantom.getObjectId());
		
		final PhantomOld leader = _clanLeaders.get(clanId);
		if (leader == phantom)
			_clanLeaders.remove(clanId);
		
		if (!isPhantomClan(clanId))
			return;
		
		// Remove orphan SiegeFlag if no online members remain in the phantom clan
		if ((online == null || online.isEmpty()) && clan.getFlag() != null)
		{
			final com.l2jmega.gameserver.model.actor.Npc flag = clan.getFlag();
			flag.deleteMe();
			clan.setFlag(null);
		}
		
		final ClanMember member = clan.getClanMember(phantom.getObjectId());
		if (member != null)
			member.setPlayerInstance(null);
	}
}
