package com.l2jmega.gameserver.model;

import com.l2jmega.gameserver.templates.StatsSet;

public class DressMe
{
    private final int _itemId;
    private int _hairId;
    private int _chestId;
    private int _legsId;
    private int _glovesId;
    private int _feetId;

    public DressMe(StatsSet set)
    {
        _itemId = set.getInteger("itemId", 0);
        _hairId = set.getInteger("hairId", 0);
        _chestId = set.getInteger("chestId", 0);
        _legsId = set.getInteger("legsId", 0);
        _glovesId = set.getInteger("glovesId", 0);
        _feetId = set.getInteger("feetId", 0);
    }

    // Construtor default para reset
    public DressMe()
    {
        _itemId = 0;
        _hairId = 0;
        _chestId = 0;
        _legsId = 0;
        _glovesId = 0;
        _feetId = 0;
    }

    public int getItemId()
    {
        return _itemId;
    }

    public int getHairId()
    {
        return _hairId;
    }

    public int getChestId()
    {
        return _chestId;
    }

    public int getLegsId()
    {
        return _legsId;
    }

    public int getGlovesId()
    {
        return _glovesId;
    }

    public int getFeetId()
    {
        return _feetId;
    }

    public void setHairId(int val)
    {
        _hairId = val;
    }

    public void setChestId(int val)
    {
        _chestId = val;
    }

    public void setLegsId(int val)
    {
        _legsId = val;
    }

    public void setGlovesId(int val)
    {
        _glovesId = val;
    }

    public void setFeetId(int val)
    {
        _feetId = val;
    }
}