package com.l2jmega.events;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ScheduledFuture;
import java.util.logging.Logger;

import com.l2jmega.commons.concurrent.ThreadPool;

import com.l2jmega.Config;
import com.l2jmega.gameserver.model.World;
import com.l2jmega.gameserver.model.actor.instance.Player;

/**
 * @author Phear3d
 */

public class AntiAfkTvt
{
	// Debug
	static boolean debug = false;
	
	// Delay between location checks , Default 20000 ms
	private final int CheckDelay = 20000;
	
	static Logger _log = Logger.getLogger(AntiAfkTvt.class.getName());
	private static final Map<Integer, AfkState> _tvtPlayerStates = new ConcurrentHashMap<>();
	private ScheduledFuture<?> _antiAfkTask;
	
	private static final class AfkState
	{
		int x;
		int y;
		int z;
		int sameLocCount;
		
		AfkState(int x, int y, int z, int sameLocCount)
		{
			this.x = x;
			this.y = y;
			this.z = z;
			this.sameLocCount = sameLocCount;
		}
	}
	
	private AntiAfkTvt()
	{
		if (Config.DEBUG_TVT)
		{
			_log.info("WARN: Auto-Kick TVT System initiated.");
		}
		_antiAfkTask = ThreadPool.scheduleAtFixedRate(new AntiAfk(), 20000, CheckDelay);
	}
	
	public void cancelTask()
	{
		if (_antiAfkTask != null)
		{
			_antiAfkTask.cancel(false);
			_antiAfkTask = null;
		}
	}
	
	private class AntiAfk implements Runnable
	{
		@Override
		public void run()
		{
			if (TvT.is_started())
			{
				final List<Player> toKick = new ArrayList<>();
				synchronized (TvT._players)
				{
					// Iterate over all participated player instances in this team
					if (TvT._players.size() <= 1)
					{
						return;
					}
					
					for (Player playerInstance : TvT._players)
					{
						if (playerInstance != null && playerInstance.isOnline() && !playerInstance.isDead() && !playerInstance.isPhantom() && !playerInstance.isGM() && !playerInstance.isImmobilized() && !playerInstance.isParalyzed() && playerInstance.isKickProtection())
						{
							if (checkPlayerAfk(playerInstance))
								toKick.add(playerInstance);
							
							if (debug)
								System.err.println("TvT Player: " + playerInstance.getName() + " " + playerInstance.getX() + " " + playerInstance.getY() + " " + playerInstance.getZ());
						}
					}
				}
				
				for (Player player : toKick)
				{
					if (player != null && player.isOnline())
					{
						if (debug)
							System.out.println("WARN: " + player.getName() + " Foi kickado do evento por inatividade.");
						
						for (Player allgms : World.getAllGMs())
							allgms.sendMessage("[SYS]: " + player.getName() + " Foi kickado do evento por inatividade.");
						
						_tvtPlayerStates.remove(player.getObjectId());
						setUserData(player);
					}
				}
			}
			else
			{
				_tvtPlayerStates.clear();
			}
		}
	}
	
	private static boolean checkPlayerAfk(Player player)
	{
		final int objectId = player.getObjectId();
		final int x = player.getX();
		final int y = player.getY();
		final int z = player.getZ();
		
		final AfkState state = _tvtPlayerStates.get(objectId);
		if (state == null)
		{
			_tvtPlayerStates.put(objectId, new AfkState(x, y, z, 1));
			return false;
		}
		
		if (x == state.x && y == state.y && z == state.z && !player.isAttackingNow() && !player.isCastingNow() && player.isOnline() && !player.isParalyzed())
		{
			state.sameLocCount++;
			// Kick after 4 same x/y/z location checks
			return state.sameLocCount >= 4;
		}
		
		state.x = x;
		state.y = y;
		state.z = z;
		state.sameLocCount = 1;
		return false;
	}
	
	public static AntiAfkTvt getInstance()
	{
		return SingletonHolder._instance;
	}
	
	private static class SingletonHolder
	{
		protected static final AntiAfkTvt _instance = new AntiAfkTvt();
	}
	
	public static void main(String[] args)
	{
		AntiAfkTvt.getInstance();
	}
	
	public static void setUserData(Player player)
	{
		if (player == null)
			return;
		
		player.teleToLocation(player.getLastX(), player.getLastY(), player.getLastZ(), 50);
		TvT.removePlayer(player);
		player.logout();
	}
	
}
