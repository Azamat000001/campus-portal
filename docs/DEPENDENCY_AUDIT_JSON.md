# Jackson и Commons Lang • аудит перед выпуском

Снимок target/pre-release-full-osv.json включает 98 зависимостей. В этом разделе разобраны 12 записей compile для jackson-databind 2.21.4, jackson-core 2.21.4 и commons-lang3 3.17.0. Сверены публичные карточки OSV, поля aliases, database_specific.severity и affected.ranges.events.fixed. Ниже первые исправленные версии в соответствующих ветках 2.21.x и 3.x. Совпадение версии с бюллетенем само по себе не доказывает достижимость проблемы в портале.

|Артефакт|Карточка OSV|CVE|Уровень|Исправлено|
|---|---|---|---|---|
|jackson-databind|[GHSA-5gvw-p9qm-jgwh](https://osv.dev/vulnerability/GHSA-5gvw-p9qm-jgwh)|CVE-2026-59889|MODERATE|2.21.5|
|jackson-databind|[GHSA-5jmj-h7xm-6q6v](https://osv.dev/vulnerability/GHSA-5jmj-h7xm-6q6v)|CVE-2026-54515|MODERATE|2.21.5|
|jackson-core|[GHSA-7hhh-6rmp-j9qf](https://osv.dev/vulnerability/GHSA-7hhh-6rmp-j9qf)|CVE-2026-89425|HIGH|2.21.7|
|jackson-databind|[GHSA-cxp5-3px4-pw24](https://osv.dev/vulnerability/GHSA-cxp5-3px4-pw24)|CVE-2026-91777|HIGH|2.21.7|
|jackson-databind|[GHSA-gx83-3vf8-gh7j](https://osv.dev/vulnerability/GHSA-gx83-3vf8-gh7j)|CVE-2026-83557|MODERATE|2.21.6|
|commons-lang3|[GHSA-j288-q9x7-2f5v](https://osv.dev/vulnerability/GHSA-j288-q9x7-2f5v)|CVE-2025-48924|MODERATE|3.18.0|
|jackson-databind|[GHSA-mhm7-754m-9p8w](https://osv.dev/vulnerability/GHSA-mhm7-754m-9p8w)|нет в OSV|MODERATE|2.21.5|
|jackson-core|[GHSA-p6pp-m3f8-5c89](https://osv.dev/vulnerability/GHSA-p6pp-m3f8-5c89)|CVE-2026-89407|HIGH|2.21.7|
|jackson-databind|[GHSA-q4xh-88c3-wmh7](https://osv.dev/vulnerability/GHSA-q4xh-88c3-wmh7)|CVE-2026-68497|HIGH|2.21.6|
|jackson-databind|[GHSA-vvgp-rfg2-7rr6](https://osv.dev/vulnerability/GHSA-vvgp-rfg2-7rr6)|CVE-2026-77310|MODERATE|2.21.5|
|jackson-databind|[GHSA-wjgm-6hv5-3cvf](https://osv.dev/vulnerability/GHSA-wjgm-6hv5-3cvf)|CVE-2026-19032|MODERATE|2.21.6|
|jackson-databind|[GHSA-wv8q-qhhj-9h54](https://osv.dev/vulnerability/GHSA-wv8q-qhhj-9h54)|CVE-2026-91776|HIGH|2.21.7|

## Рекомендация

Для 11 записей Jackson (5 HIGH, 6 MODERATE) общий минимум в ветке 2.21.x — 2.21.7. Проверены ответы HTTP 200 на HEAD в Maven Central для [BOM](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/jackson-bom/2.21.7/jackson-bom-2.21.7.pom), [core](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-core/2.21.7/jackson-core-2.21.7.pom) и [databind](https://repo.maven.apache.org/maven2/com/fasterxml/jackson/core/jackson-databind/2.21.7/jackson-databind-2.21.7.pom). Согласуйте модули через BOM. Для commons-lang3 минимум по [CVE-2025-48924](https://github.com/advisories/GHSA-j288-q9x7-2f5v) — 3.18.0.

Этот аудит не меняет POM. После обновления проверьте effective-pom и дерево зависимостей, собранный JAR, mvn verify и регрессию сериализации DTO, дат и аудита. Повторно просканируйте все разрешённые версии. До этого записи остаются открытыми для исходного снимка.
