package com.l2jmega.gameserver.network.clientpackets;

import hwid.Hwid;
import hwid.HwidConfig;

import com.l2jmega.Config;
import com.l2jmega.gameserver.model.actor.instance.Player;
import com.l2jmega.gameserver.network.serverpackets.KeyPacket;
import com.l2jmega.gameserver.network.serverpackets.L2GameServerPacket;

import java.util.logging.Logger;

public final class ProtocolVersion extends L2GameClientPacket {
    private static final Logger _log = Logger.getLogger(ProtocolVersion.class.getName());

    private int _version;
    private byte[] _data;
    private String _hwidHdd = "NoHWID-HD";
    private String _hwidMac = "NoHWID-MAC";
    private String _hwidCPU = "NoHWID-CPU";
    Player player;

    @Override
    protected void readImpl() {
        String clientIp = getClient().getConnection().getInetAddress() != null 
            ? getClient().getConnection().getInetAddress().getHostAddress() : "unknown IP";

        if (_buf.remaining() < 4) {
            _log.warning("Pacote ProtocolVersion incompleto de " + clientIp + ": apenas " + _buf.remaining() + " bytes disponíveis");
            getClient().close(new KeyPacket(getClient().enableCrypt()));
            return;
        }

        _version = readD();

        if (Hwid.isProtectionOn()) {
            if (_buf.remaining() >= 260) {
                _data = new byte[260];
                readB(_data);

                if (_buf.remaining() >= 2) {
                    _hwidHdd = readS();
                    if (_buf.remaining() >= 2) {
                        _hwidMac = readS();
                        if (_buf.remaining() >= 2) {
                            _hwidCPU = readS();
                        } else {
                            _log.warning("HWID-CPU não recebido de " + clientIp + ", usando valor padrão");
                            _hwidCPU = "NoHWID-CPU";
                        }
                    } else {
                        _log.warning("HWID-MAC não recebido de " + clientIp + ", usando valor padrão");
                        _hwidMac = "NoHWID-MAC";
                    }
                } else {
                    _log.warning("HWID-HDD não recebido de " + clientIp + ", usando valor padrão");
                    _hwidHdd = "NoHWID-HD";
                }
            } else {
                _log.warning("Pacote ProtocolVersion com menos de 260 bytes para HWID de " + clientIp + ", usando valores padrão");
                _hwidHdd = "NoHWID-HD";
                _hwidMac = "NoHWID-MAC";
                _hwidCPU = "NoHWID-CPU";
            }
        }
    }

    @Override
    protected void runImpl() {
        String clientIp = getClient().getConnection().getInetAddress() != null 
            ? getClient().getConnection().getInetAddress().getHostAddress() : "unknown IP";

        if (_version == -2) {
            _log.info("Cliente " + clientIp + " enviou versão -2. Permitindo conexão.");
            // Conexão permitida para depuração
        }

        if (_version < Config.MIN_PROTOCOL_REVISION || _version > Config.MAX_PROTOCOL_REVISION) {
            _log.warning("Cliente: " + clientIp + " -> Protocol Revision: " + _version + " is invalid. Minimum and maximum allowed are: " + Config.MIN_PROTOCOL_REVISION + " and " + Config.MAX_PROTOCOL_REVISION + ". Closing connection.");
            getClient().close((L2GameServerPacket) null);
            return;
        }

        getClient().sendPacket(new KeyPacket(getClient().enableCrypt()));
        getClient().setRevision(_version);

        if (Hwid.isProtectionOn()) {
            if (_hwidHdd.equals("NoGuard") && _hwidMac.equals("NoGuard") && _hwidCPU.equals("NoGuard")) {
                _log.warning("HWID Status: No Client side dlls from " + clientIp);
                getClient().close(new KeyPacket(getClient().enableCrypt()));
                return;
            }

            switch (HwidConfig.GET_CLIENT_HWID) {
                case 1:
                    getClient().setHWID(_hwidHdd);
                    break;
                case 2:
                    getClient().setHWID(_hwidMac);
                    break;
                case 3:
                    getClient().setHWID(_hwidCPU);
                    break;
                default:
                    _log.warning("Configuração HWID inválida: " + HwidConfig.GET_CLIENT_HWID + " para cliente " + clientIp);
                    break;
            }
        }
    }
}