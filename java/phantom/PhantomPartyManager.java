package phantom;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

import com.l2jmega.Config;
import com.l2jmega.commons.concurrent.ThreadPool;
import com.l2jmega.gameserver.model.L2Party;
import com.l2jmega.gameserver.model.L2Party.MessageType;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.instance.Player;

/**
 * Forms and maintains cohesive L2Party groups for Phantoms using a single async scheduled task.
 */
public final class PhantomPartyManager
{
	private static final Logger _log = Logger.getLogger(PhantomPartyManager.class.getName());
	private static final PhantomPartyManager _instance = new PhantomPartyManager();
	
	private final Set<Integer> _activePhantoms = ConcurrentHashMap.newKeySet();
	private ScheduledFuture<?> _formTask;
	
	public static PhantomPartyManager getInstance()
	{
		return _instance;
	}
	
	private PhantomPartyManager()
	{
	}
	
	public synchronized void init()
	{
		if (!Config.ENABLE_PHANTOM_PARTY)
			return;
		if (_formTask != null && !_formTask.isCancelled())
			return;
		
		final long intervalMs = Config.PHANTOM_PARTY_FORM_INTERVAL * 1000L;
		_formTask = ThreadPool.scheduleAtFixedRate(this::formPartiesTick, intervalMs, intervalMs);
		if (Config.PHANTOM_CONSOLE_LOGS)
			_log.info("[Phantom][Party] Iniciado (intervalo=" + Config.PHANTOM_PARTY_FORM_INTERVAL + "s, maxSize=" + Config.PHANTOM_PARTY_MAX_SIZE + ").");
	}
	
	public void registerPhantom(PhantomOld phantom)
	{
		if (phantom != null)
			_activePhantoms.add(phantom.getObjectId());
	}
	
	/**
	 * Groups the given online Phantoms into a real L2Party so members share buffs/heals
	 * and never trigger friendly fire against each other.
	 */
	public L2Party formPartyFromList(List<PhantomOld> members)
	{
		if (members == null || members.size() < 2)
			return null;
		final PhantomOld leader = members.get(0);
		if (leader == null || !leader.isOnline())
			return null;
		final L2Party party = leader.getParty() != null ? leader.getParty() : new L2Party(leader, L2Party.ITEM_LOOTER);
		for (int i = 1; i < members.size(); i++)
		{
			final PhantomOld member = members.get(i);
			if (member != null && member.isOnline() && member.getParty() == null)
				party.addPartyMember(member);
		}
		return party;
	}
	
	public void onPhantomDespawn(PhantomOld phantom)
	{
		if (phantom == null)
			return;
		_activePhantoms.remove(phantom.getObjectId());
		final L2Party party = phantom.getParty();
		if (party != null)
			party.removePartyMember(phantom, MessageType.Disconnected);
	}
	
	public List<PhantomOld> getOnlineRegisteredPhantoms()
	{
		final List<PhantomOld> result = new ArrayList<>();
		for (int objectId : _activePhantoms)
		{
			final Player p = World.getInstance().getPlayer(objectId);
			if (p instanceof PhantomOld && p.isOnline() && !p.isDead() && !p._inEventTvT && !p._inEventCTF)
				result.add((PhantomOld) p);
		}
		return result;
	}
	
	private void formPartiesTick()
	{
		if (!Config.ENABLE_PHANTOM_PARTY)
			return;
		
		final List<PhantomOld> free = new ArrayList<>();
		for (PhantomOld p : getOnlineRegisteredPhantoms())
		{
			if (p.getParty() == null)
				free.add(p);
		}
		
		if (free.size() < 2)
			return;
		
		final int maxSize = Config.PHANTOM_PARTY_MAX_SIZE;
		final List<PhantomOld> pool = new ArrayList<>(free);
		
		while (pool.size() >= 2)
		{
			final PhantomOld leader = pool.remove(0);
			final List<PhantomOld> members = new ArrayList<>();
			members.add(leader);
			
			// Prioritize same clan, then same ally when enabled
			if (Config.PHANTOM_PARTY_PREFER_CLAN_ALLY && leader.getClanId() > 0)
			{
				pullMatching(pool, members, maxSize, p -> p.getClanId() == leader.getClanId());
				if (members.size() < maxSize && leader.getAllyId() > 0)
					pullMatching(pool, members, maxSize, p -> p.getAllyId() == leader.getAllyId());
			}
			
			// Require support/healer when configured and available
			if (Config.PHANTOM_PARTY_REQUIRE_SUPPORT && members.size() < maxSize && !hasSupport(members))
			{
				pullMatching(pool, members, maxSize, p -> {
					final PhantomClassProfile.Archetype arch = PhantomClassProfile.getProfile(p.getClassId()).archetype;
					return arch == PhantomClassProfile.Archetype.SUPPORT;
				});
			}
			
			// Fill remaining slots
			while (members.size() < maxSize && !pool.isEmpty())
				members.add(pool.remove(0));
			
			if (members.size() < 2)
				continue;
			
			final L2Party party = new L2Party(leader, L2Party.ITEM_LOOTER);
			for (int i = 1; i < members.size(); i++)
			{
				final PhantomOld member = members.get(i);
				if (member.isOnline() && member.getParty() == null)
					party.addPartyMember(member);
			}
			if (Config.PHANTOM_DEBUG_LOGS)
				_log.info("[Phantom][Party] Party formada (lider=" + leader.getName() + ", membros=" + members.size() + ").");
		}
	}
	
	private interface Matcher
	{
		boolean test(PhantomOld phantom);
	}
	
	private static void pullMatching(List<PhantomOld> pool, List<PhantomOld> target, int maxSize, Matcher matcher)
	{
		for (int i = 0; i < pool.size() && target.size() < maxSize; )
		{
			final PhantomOld candidate = pool.get(i);
			if (matcher.test(candidate))
			{
				target.add(candidate);
				pool.remove(i);
			}
			else
				i++;
		}
	}
	
	private static boolean hasSupport(List<PhantomOld> members)
	{
		for (PhantomOld p : members)
		{
			if (PhantomClassProfile.getProfile(p.getClassId()).archetype == PhantomClassProfile.Archetype.SUPPORT)
				return true;
		}
		return false;
	}
}
