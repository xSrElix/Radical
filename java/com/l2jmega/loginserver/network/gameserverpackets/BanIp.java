package com.l2jmega.loginserver.network.gameserverpackets;

import com.l2jmega.loginserver.network.clientpackets.ClientBasePacket;

public class BanIp extends ClientBasePacket
{
	private final String _ip;
	
	public BanIp(final byte[] decrypt)
	{
		super(decrypt);
		_ip = readS();
	}
	
	public String getIp()
	{
		return _ip;
	}
}
