package com.l2jmega.gameserver.geoengine.pathfinding;

import com.l2jmega.gameserver.geoengine.GeoEngine;
import com.l2jmega.gameserver.geoengine.geodata.ABlock;
import com.l2jmega.gameserver.geoengine.geodata.GeoLocation;

/**
 * @author Hasha
 */
public class Node
{
	// reusable node coords and nswe flag
	private final GeoLocation _loc = new GeoLocation(0, 0, (short) 0, (byte) 0);
	private boolean _active = false;
	
	// node parent (for reverse path construction)
	private Node _parent;
	// node child (for moving over nodes during iteration)
	private Node _child;
	
	// node G cost (movement cost = parent movement cost + current movement cost)
	private double _cost = -1000;
	
	public void setLoc(int x, int y, int z)
	{
		final ABlock block = GeoEngine.getInstance().getBlock(x, y);
		if (block.hasGeoPos())
		{
			final int index = block.getIndexNearest(x, y, z);
			_loc.setRaw(x, y, block.getHeight(index), block.getNswe(index));
		}
		else
		{
			_loc.setRaw(x, y, (short) z, (byte) 0xFF);
		}
		_active = true;
	}
	
	public boolean isActive()
	{
		return _active;
	}
	
	public GeoLocation getLoc()
	{
		return _loc;
	}
	
	public void setParent(Node parent)
	{
		_parent = parent;
	}
	
	public Node getParent()
	{
		return _parent;
	}
	
	public void setChild(Node child)
	{
		_child = child;
	}
	
	public Node getChild()
	{
		return _child;
	}
	
	public void setCost(double cost)
	{
		_cost = cost;
	}
	
	public double getCost()
	{
		return _cost;
	}
	
	public void free()
	{
		// mark node inactive (keep reusable GeoLocation)
		_active = false;
		
		// reset node parent, child and cost
		_parent = null;
		_child = null;
		_cost = -1000;
	}
}