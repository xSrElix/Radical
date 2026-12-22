# ⚔️ L2JRadical — Lineage II Interlude

Projeto baseado na **L2jMega (Interlude)** com foco em estabilidade, segurança contra exploits, otimização de desempenho e melhorias nos sistemas de AutoFarm e Offline Farm.

---

## ✨ Principais Melhorias & Recursos

### 🛡️ Segurança & Anti-Exploit
* **Proteção de Bypasses (`RequestBypassToServer`):** Blindagem contra escalação de privilégios, corrupção de clã e execução de bypasses não autorizados.
* **Comércio & Inventário:** Proteção em `MultiSellChoose` e `TradeDone` contra *integer overflow* e exploração de trocas remotas.
* **Warehouse & Enchant:** Validações reforçadas nos pacotes `SendWarehouseDepositList`, `SendWarehouseWithdrawList` e `RequestEnchantItem`.
* **Rede & Pacotes (`L2GamePacketHandler` / `L2GameClient`):** Controle contra *packet burst*, proteção de conexões JDBC e prevenção de quedas de cliente.

### ⚡ Performance & Estabilidade
* **Core & Banco de Dados:** Otimização de `ThreadPool`, `TaskManagers` e execução de consultas SQL assíncronas.
* **Gestão de Memória:** Correção de *memory leaks* gerais e vazamento de memória no sistema de `AutoPotion`.
* **Inteligência Artificial & Mundo:** Refatoração em `KnownList` e `AttackableAI` para redução de consumo de CPU.
* **Prevenção de Erros Críticos:** Correções de `NullPointerException` durante `cleanup()`, logout e remoção de personagens do `World`.

### 🤖 AutoFarm & Offline Farm
* **Persistência de Estado:** Salvamento e restauração automática de buffs, toggles (páginas 1 a 10) e `AutoSS` ao ativar o Offline Farm.
* **Login Seguro:** Tratamento adequado ao conectar diretamente sobre uma conta com personagem ativo em Offline Farm.

### 📦 Datapack & Sistemas
* **Estrutura Integrada:** Source e Datapack (`data`, `html`, `xml`, `config`, `scripts` e `sql`) organizados no mesmo repositório.
* **Sistemas Revisados:** Ajustes gerais nos *Managers*, eventos PvP/Arena e sistema de *Phantoms*.

---

## 📁 Estrutura do Repositório

```text
├── java/               # Código-fonte principal (Core / GameServer / LoginServer)
├── lib/                # Bibliotecas de dependências para compilação
├── L2jMega-Server/     # Datapack, configurações, scripts, HTMLs, XMLs e SQLs
└── build.xml           # Script Apache Ant para compilação
```

---

## 🛠️ Como Compilar e Configurar

### Pré-requisitos
* **Java JDK** (compatível com a base L2jMega)
* **Apache Ant** (ou IDE com suporte a Ant, como Eclipse / IntelliJ IDEA)
* **Servidor MySQL / MariaDB**

### Passos para Build
1. Clone este repositório:
   ```bash
   git clone https://github.com
   ```
2. Execute o `build.xml` via Apache Ant (ou pela sua IDE) para gerar o `l2jmega.jar`.
3. Importe os arquivos da pasta `sql` no seu banco de dados MySQL.
4. Configure os arquivos de conexão e servidor em `L2jMega-Server/game/config` e `L2jMega-Server/login/config`.
5. Inicie o LoginServer e o GameServer.

---

## 🤝 Créditos & Comunidade
* **Base Original:** Equipe L2jMega
* **Desenvolvimento & Otimizações:** [xSrElix](https://github.com)
