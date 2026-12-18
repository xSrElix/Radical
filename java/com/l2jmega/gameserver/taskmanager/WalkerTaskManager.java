package com.l2jmega.gameserver.taskmanager;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Level;
import java.util.logging.Logger;

import com.l2jmega.commons.concurrent.ThreadPool;

import com.l2jmega.gameserver.model.actor.instance.Walker;

/**
 * Handles {@link Walker} waiting state case, when they got a delay option on their WalkNode.
 */
public final class WalkerTaskManager implements Runnable
{
	private static final Logger _log = Logger.getLogger(WalkerTaskManager.class.getName());
	private final Map<Walker, Long> _walkers = new ConcurrentHashMap<>();
	
	protected WalkerTaskManager()
	{
		// Run task each second.
		ThreadPool.scheduleAtFixedRate(this, 1000, 1000);
	}
	
	/**
	 * Adds {@link Walker} to the WalkerTaskManager.
	 * @param walker : Walker to be added.
	 * @param delay : The delay to add.
	 */
	public final void add(Walker walker, int delay)
	{
		_walkers.put(walker, System.currentTimeMillis() + delay);
	}
	
	@Override
	public final void run()
	{
		// List is empty, skip.
		if (_walkers.isEmpty())
			return;
		
		// Get current time.
		final long time = System.currentTimeMillis();
		
		// Loop all Walkers.
		for (Map.Entry<Walker, Long> entry : _walkers.entrySet())
		{
			final Walker walker = entry.getKey();
			try
			{
				if (walker == null)
				{
					_walkers.remove(walker);
					continue;
				}
				
				// Time hasn't passed yet, skip.
				if (time < entry.getValue())
					continue;
				
				// Release it from the map before moving so exceptions cannot leave it stuck.
				_walkers.remove(walker);
				walker.getAI().moveToNextPoint();
			}
			catch (Exception e)
			{
				_walkers.remove(walker);
				_log.log(Level.WARNING, "WalkerTaskManager: error processing " + walker, e);
			}
		}
	}
	
	public static final WalkerTaskManager getInstance()
	{
		return SingletonHolder.INSTANCE;
	}
	
	private static class SingletonHolder
	{
		protected static final WalkerTaskManager INSTANCE = new WalkerTaskManager();
	}
}