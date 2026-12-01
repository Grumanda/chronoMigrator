# ChronoMigrator

ChronoMigrator ist eine Java-25-Bibliothek für PostgreSQL-Migrationen über JDBC. Die einbindende Anwendung stellt einen PostgreSQL-JDBC-Treiber und eine konfigurierte `DataSource` bereit.

## Einbindung und Start

Nach dem Veröffentlichen beziehungsweise lokalen Installieren des Artefakts:

```xml
<dependency>
    <groupId>de.grumanda</groupId>
    <artifactId>ChronoMigrator</artifactId>
    <version>1.0-SNAPSHOT</version>
</dependency>
```

Die Migration muss synchron im Einstiegspunkt **vor** der Initialisierung anderer Anwendungskomponenten aufgerufen werden:

```java
import de.grumanda.ChronoMigrator;
import de.grumanda.configuration.ChronoMigratorSpecification;

var specification = ChronoMigratorSpecification.builder()
        .dataSource(dataSource)
        .scriptPath("db/migration")
        .scriptNamePrefix("dummyData")
        .build();

new ChronoMigrator(specification).migrate();
// Start the application only after migrations succeed.
```

`scriptPath` ist ein relativer Classpath-Ordner ohne führenden oder abschließenden Schrägstrich, z. B. `src/main/resources/db/migration` im Projekt für `db/migration`. Skripte werden direkt in diesem Ordner gesucht, auch wenn sie in einem JAR liegen. Ein fehlender Ordner oder ein Präfix ohne passende Skripte ist ein Fehler.

## Skripte und Protokoll

SQL-Dateien müssen UTF-8 verwenden und dem Schema `<prefix>.yyyy_MM_dd_HHmm_<beschreibung>.sql` folgen, z. B. `dummyData.2026_12_01_2330_randomtext.sql`. Die Uhrzeit ist 24-stündig; bei gleichem Datum und gleicher Uhrzeit entscheidet der vollständige Dateiname alphabetisch. Dateien anderer Präfixe und Unterordner werden ignoriert. Ungültige Namen mit dem konfigurierten Präfix und der Endung `.sql`, ungültige Zeitstempel und doppelte Dateinamen führen zum Fehler.

Die mitgelieferte Datei unter `de/grumanda/randomdatabasescripts` ist lediglich ein Beispiel und setzt eine bereits vorhandene Tabelle `randomtable` voraus.

Die Bibliothek erstellt bei Bedarf im aktuellen PostgreSQL-Schema die Tabelle `"ChronoMigratorProtocol"`. Sie enthält nur den Namen der zuletzt erfolgreich ausgeführten Migration. Neue Skripte müssen deshalb **nach** dem zuletzt ausgeführten Skript einsortiert werden; nachträglich früher einsortierte Skripte werden nicht erkannt oder ausgeführt. Bereits veröffentlichte Skripte dürfen weder entfernt, umbenannt noch geändert werden. Fehlt das zuletzt protokollierte Skript, bricht der Start ab. Die Tabelle darf nicht mit anderen unabhängigen Migrationsverzeichnissen geteilt werden.

Alle ausstehenden Skripte und Protokolländerungen laufen in einer gemeinsamen PostgreSQL-Transaktion, geschützt durch einen transaktionsgebundenen Advisory Lock gegen parallele Migrator-Starts. Bei einem Fehler wird zurückgerollt und eine `ChronoMigratorException` geworfen; die Anwendung darf diese nicht ignorieren, wenn sie bei Migrationsfehlern nicht starten soll. Verbindungs-, Berechtigungs- und SQL-Fehler werden nicht als fehlende Tabelle behandelt. Die Datenbankverbindung muss Tabellen im aktuellen Schema erstellen und Advisory Locks verwenden dürfen.

Die Skripte werden vollständig an PostgreSQL JDBC übergeben und dürfen keine eigenen Transaktionsbefehle wie `BEGIN`, `COMMIT` oder `ROLLBACK` enthalten. PostgreSQL-Befehle, die nicht innerhalb einer Transaktion erlaubt sind, werden nicht unterstützt. Der Rollback gilt nur für transaktionale Datenbankänderungen; externe Seiteneffekte können nicht rückgängig gemacht werden.
