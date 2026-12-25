package com.l2jmega.gameserver.network.gameserverpackets;

public class BanIp extends GameServerBasePacket
{
	public BanIp(String ip)
	{
		writeC(0x07);
		writeS(ip);
	}
	
	@Override
	public byte[] getContent()
	{
		return getBytes();
	}
}
