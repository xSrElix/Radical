package com.l2jmega.events.manager;

import java.util.logging.Logger;

import com.l2jmega.Config;
import com.l2jmega.events.LastHero;

public class LastHeroEventManager
{
    // Declaração do Logger — ESSA LINHA ESTAVA FALTANDO!
    protected static final Logger _log = Logger.getLogger(LastHeroEventManager.class.getName());
    
    private static LastHeroEventManager instance;

    public static LastHeroEventManager getInstance()
    {
        if (instance == null)
            instance = new LastHeroEventManager();
        return instance;
    }

    private LastHeroEventManager()
    {
        if (Config.LASTHERO_ENABLED)
        {
            for (String time : Config.LASTHERO_START_TIME)
            {
                LastHero event = LastHero.getInstance(); // Singleton
                event.setEventStartTime(time);
                EventsGlobalTask.getInstance().registerNewEventTask(event);
            }
            _log.info("LastHero Event Manager: Registered " + Config.LASTHERO_START_TIME.size() + " schedules.");
        }
        else
        {
            _log.info("LastHero Event Manager: Disabled in config.");
        }
    }
}