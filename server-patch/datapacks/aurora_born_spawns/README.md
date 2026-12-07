# aurora_born_spawns

Datapack para permitir o spawn natural do **Born in Chaos** nos biomas do
**Aurora Mortis**.

## Por que é necessário

O `born_in_chaos` registra os mobs com biomes `forge:any`, mas o predicado de
spawn natural de cada mob (decompilado do
`...NaturalnoieUsloviiePoiavlieniiaSushchnostiProcedure`) exige, para o
Overworld, que o bioma esteja em um destes tags:

- `#minecraft:is_overworld`
- `#terralith:all_terralith_biomes`
- `#alexscaves:toxic_caves`

Os 11 biomas de `aurora_mortis_biomes-1.0.3` **não** estão em nenhum desses
tags (o jar não contém nenhum `tags/worldgen/biome`). Consequência: o predicado
do mod retorna `false` antes do KubeJS `checkSpawn`, e nenhum mob do mod nasce
naturalmente nesses biomas — mesmo com o gamerule do mob ligado e o script de
restrição desligado.

Este datapack adiciona os 11 biomas a `#minecraft:is_overworld` (`replace:
false`), que é o tag semanticamente correto para biomas do Overworld.

## Instalação

A pasta já foi enviada para `world/datapacks/aurora_born_spawns/` no servidor.
É preciso **reiniciar o servidor** (ou `/reload`) para o tag ser carregado.

## Verificação

Após reiniciar, em `DimensaoMedo` (bioma `dominio_do_pesadelo`, escuro e com
`doMobSpawning=true`) os mobs devem passar a nascer naturalmente. O `world`
principal fica com `DayTime=1000` travado (dia perpetuo), então só nascerão em
cavernas com luz 0; para spawn na superfície é preciso liberar o ciclo diurno.
