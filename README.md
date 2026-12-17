# anarchia-autorskicore (Paper 1.21.4)

Autorski core serwera. Etap 1: domki, tpa, spawn, tp, msg/reply/ignoruj, kosz, kowadlo, repair/repairall,
fly, gamma, vanish, afk, zestawy (GUI), settings (GUI), statystyki, topka, rangi (ranga + prefiks na czacie),
sklep z sercami, komendy admina (ban/tempban/unban, mute/tempmute/unmute, kick, check, heal, feed, god, gm, speed, clear, invsee, endersee, tphere, broadcast, clearchat), pomoc/poradnik/zmiany/discord/wersja.

## Budowanie jara
Opcja A (GitHub, bez instalowania czegokolwiek):
1. Utworz repozytorium na GitHubie i wrzuc caly ten folder (razem z `.github`).
2. Wejdz w zakladke Actions -> Build -> po zakonczeniu pobierz artefakt `anarchia-autorskicore` (jar).

Opcja B (lokalnie): Java 21 + Gradle 8.12+, potem `gradle build`. Jar: `build/libs/anarchia-autorskicore-1.0.0.jar`.

Jar wrzuc do `plugins/` serwera Paper 1.21.4. Konfiguracja: `config.yml`, zestawy: `kits.yml`.

## Uprawnienia (domyslnie tylko OP)
anarchia.core.fly, vanish, vanish.see, repair, repairall, kowadlo, tp, tp.bypass, setspawn, rank, serca, msg.bypass
Limity domkow: anarchia.core.homes.<liczba> (np. anarchia.core.homes.10)

Uprawnienia adminow: anarchia.core.admin.<komenda> (np. anarchia.core.admin.ban), domyslnie OP.
Pod vanishem Twoja ranga zmienia sie na `vanish.display-rank` z config.yml i wraca po wylaczeniu.

Dodatkowo: /wymiana (bezpieczna wymiana z akceptacja obu stron), /report, /helpop, /reports (admin), /kowal (naprawa za przedmioty, ceny w config.yml -> kowal), /tp <x> <y> <z>.
Administracja dostaje zgloszenia przy uprawnieniu anarchia.core.staff.
