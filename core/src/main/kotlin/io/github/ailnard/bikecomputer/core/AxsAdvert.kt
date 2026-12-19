package io.github.ailnard.bikecomputer.core

/*
 * Akkustand der SRAM-AXS-Teile aus ihren BLE-Werbepaketen (SEN-7), ohne Kopplung und ohne Verbindung.
 *
 * Das Format ist nicht offiziell, sondern nachgebaut [ANNAHME]. Quelle: r0adkll/cassette, docs/protocol.md
 * (MIT-Lizenz), Abschnitte 3 und 6. Alle Zahlen sind little-endian.
 *
 * - Herstellerdaten (AD-Typ 0xFF), Firma 0x0933: Liste aus Einträgen `[typ u16][länge u8][daten]`.
 *   Typ 0x0400 = Akku: `mV u16, status u8, 0x80, prozent u8` (0xFF = keine Prozentangabe, Knopfzelle).
 *   Typ 0x0101 = Kopie des Dienstrahmens.
 * - Dienstdaten (AD-Typ 0x16), UUID 0xFE51: Rahmen mit Flags, Seriennummer, Modell und Bauteiltyp.
 *
 * Ein Werbepaket kann zwei 0xFF-Strukturen derselben Firma enthalten. Android behält davon in
 * `getManufacturerSpecificData()` nur die letzte, deshalb werden hier die Rohbytes gelesen.
 */

/** Rolle eines AXS-Teils am Rad. */
enum class AxsRole(val label: String) {
    REAR_DERAILLEUR("Schaltwerk"),
    FRONT_DERAILLEUR("Umwerfer"),
    SHIFTER_LEFT("Schalthebel links"),
    SHIFTER_RIGHT("Schalthebel rechts"),
    OTHER("AXS-Teil"),
}

/** Vom Teil gemeldeter Zustand, Reihenfolge von schlecht nach gut. */
enum class AxsBatteryStatus(val label: String) {
    CRITICAL("sofort laden"),
    LOW("niedrig"),
    OK("gut"),
}

/**
 * Akkustand eines Teils. [percent] ist `null`, wenn das Teil keinen meldet (Knopfzelle).
 * [reportedStatus] ist `null`, wenn das Teil keinen Zustand meldet (Statusbyte 0).
 */
data class AxsBattery(val millivolts: Int, val reportedStatus: AxsBatteryStatus?, val percent: Int?) {
    /** Akkupack (ca. 8 V) statt Knopfzelle. */
    val isPack: Boolean get() = millivolts >= AxsAdvertParser.PACK_MIN_MV

    /**
     * Zustand für Anzeige und Warnung. Mit Prozentangabe nach SRAMs Schwellen (über 20 gut, 6–20 niedrig,
     * 1–5 kritisch), weil Simons Rival-Schaltwerk bei 65 % „niedrig“ meldete (Test 2026-12-19).
     * Ohne Prozent der gemeldete Zustand, sonst die Spannung der Knopfzelle (über 2,4 V gut, über 2,2 V niedrig).
     * `null`, wenn sich nichts ableiten lässt.
     */
    val status: AxsBatteryStatus?
        get() = when {
            percent != null && percent > 20 -> AxsBatteryStatus.OK
            percent != null && percent >= 6 -> AxsBatteryStatus.LOW
            percent != null && percent >= 1 -> AxsBatteryStatus.CRITICAL
            reportedStatus != null -> reportedStatus
            isPack -> null
            millivolts > 2400 -> AxsBatteryStatus.OK
            millivolts > 2200 -> AxsBatteryStatus.LOW
            millivolts > 0 -> AxsBatteryStatus.CRITICAL
            else -> null
        }
}

/** Inhalt eines AXS-Werbepakets. Fehlt die Seriennummer, ordnet man das Teil über die BLE-Adresse zu. */
data class AxsAdvert(val serial: Long?, val role: AxsRole?, val battery: AxsBattery?)

object AxsAdvertParser {
    const val COMPANY_ID = 0x0933
    const val SERVICE_UUID16 = 0xFE51
    /** Ab dieser Spannung ist es ein Akkupack, darunter eine Knopfzelle. */
    const val PACK_MIN_MV = 5000

    private const val AD_SERVICE_DATA_16 = 0x16
    private const val AD_MANUFACTURER = 0xFF
    private const val REC_BATTERY = 0x0400
    private const val REC_SERVICE_FRAME = 0x0101

    /** Liest das rohe Werbepaket (`ScanRecord.bytes`). `null`, wenn es kein AXS-Paket ist. */
    fun parse(raw: ByteArray): AxsAdvert? {
        val manufacturer = mutableListOf<ByteArray>()
        var serviceFrame: ByteArray? = null
        var i = 0
        while (i < raw.size) {
            val len = raw.u8(i)
            if (len == 0 || i + len >= raw.size) break // Android füllt mit Nullen auf; abgeschnittene Struktur
            val type = raw.u8(i + 1)
            val data = raw.copyOfRange(i + 2, i + 1 + len)
            if (data.size >= 2) {
                val id = data.u16(0)
                if (type == AD_MANUFACTURER && id == COMPANY_ID) manufacturer += data.copyOfRange(2, data.size)
                if (type == AD_SERVICE_DATA_16 && id == SERVICE_UUID16) serviceFrame = data.copyOfRange(2, data.size)
            }
            i += len + 1
        }
        if (manufacturer.isEmpty() && serviceFrame == null) return null

        var battery: AxsBattery? = null
        // Jede Struktur einzeln: Hinter dem Rahmen-Eintrag steht manchmal ein loses Byte.
        manufacturer.forEach { payload ->
            records(payload).forEach { (recType, value) ->
                when (recType) {
                    REC_BATTERY -> battery = battery(value) ?: battery
                    REC_SERVICE_FRAME -> if (serviceFrame == null) serviceFrame = value
                }
            }
        }
        val frame = serviceFrame?.let { serviceFrame(it) }
        if (frame == null && battery == null) return null
        return AxsAdvert(frame?.serial, frame?.role, battery)
    }

    /** Einträge `[typ u16][länge u8][daten]`; ein abgeschnittener letzter Eintrag wird verworfen. */
    internal fun records(payload: ByteArray): List<Pair<Int, ByteArray>> {
        val out = mutableListOf<Pair<Int, ByteArray>>()
        var p = 0
        while (p + 3 <= payload.size) {
            val len = payload.u8(p + 2)
            if (p + 3 + len > payload.size) break
            out += payload.u16(p) to payload.copyOfRange(p + 3, p + 3 + len)
            p += 3 + len
        }
        return out
    }

    private fun battery(v: ByteArray): AxsBattery? {
        if (v.size < 5) return null
        val mv = v.u16(0)
        if (mv == 0) return null
        val status = when (v.u8(2)) {
            1 -> AxsBatteryStatus.CRITICAL
            2 -> AxsBatteryStatus.LOW
            3 -> AxsBatteryStatus.OK
            else -> null
        }
        val percent = v.u8(4).takeIf { it <= 100 }
        return AxsBattery(mv, status, percent)
    }

    internal data class Frame(val serial: Long, val role: AxsRole?)

    /** Dienstrahmen 0xFE51. Felder stehen nur da, wenn ihr Flag gesetzt ist. Ohne Seriennummer ungültig. */
    internal fun serviceFrame(f: ByteArray): Frame? {
        if (f.isEmpty()) return null
        val flags = f.u8(0)
        var p = 1
        fun need(n: Int) = p + n <= f.size
        var flags2 = 0
        if (flags and 0x01 != 0) { if (!need(1)) return null; flags2 = f.u8(p); p += 1 }
        if (flags and 0x02 != 0) p += 7
        if (flags and 0x04 == 0 || !need(4)) return null
        val serial = f.u32(p); p += 4
        var model: Int? = null
        if (flags and 0x08 != 0) { if (!need(2)) return null; model = f.u16(p); p += 2 }
        if (flags and 0x20 != 0) p += 2
        if (flags and 0x40 != 0) p += 3
        if (flags and 0x80 != 0) p += 4
        val deviceType = if (flags2 and 0x02 != 0 && need(1)) f.u8(p) else null
        return Frame(serial, deviceType?.let { roleOfType(it) } ?: model?.let { roleOfModel(it) })
    }

    internal fun roleOfType(t: Int): AxsRole = when (t) {
        0 -> AxsRole.SHIFTER_LEFT
        1 -> AxsRole.SHIFTER_RIGHT
        0x80 -> AxsRole.FRONT_DERAILLEUR
        0x81 -> AxsRole.REAR_DERAILLEUR
        else -> AxsRole.OTHER
    }

    private val RD_MODELS = setOf(1000, 1001, 1013, 1014, 1033, 1036, 1056, 1058, 1059, 1060, 1066, 1070, 1071, 1074, 1075, 1081, 1082, 1132, 1133, 1138, 1139)
    private val FD_MODELS = setOf(1002, 1003, 1037, 1045, 1051)
    private val SHIFTER_RIGHT_MODELS = setOf(1004, 1006, 1008, 1010, 1035, 1047, 1083, 1091, 1093, 1095, 1097, 1099, 1113)
    private val SHIFTER_LEFT_MODELS = setOf(1005, 1007, 1009, 1011, 1034, 1046, 1084, 1090, 1092, 1094, 1096, 1098, 1112)

    /** Nur für Rahmen ohne Typbyte (Bakenrahmen der Schalthebel). */
    internal fun roleOfModel(m: Int): AxsRole = when (m) {
        in RD_MODELS -> AxsRole.REAR_DERAILLEUR
        in FD_MODELS -> AxsRole.FRONT_DERAILLEUR
        in SHIFTER_RIGHT_MODELS -> AxsRole.SHIFTER_RIGHT
        in SHIFTER_LEFT_MODELS -> AxsRole.SHIFTER_LEFT
        else -> AxsRole.OTHER
    }

    private fun ByteArray.u8(i: Int) = this[i].toInt() and 0xFF
    private fun ByteArray.u16(i: Int) = u8(i) or (u8(i + 1) shl 8)
    private fun ByteArray.u32(i: Int) = u16(i).toLong() or (u16(i + 2).toLong() shl 16)
}

/** Letzter bekannter Stand eines AXS-Teils. [batteryTimeMs] ist die Zeit der letzten Akkumeldung. */
data class AxsComponent(
    val address: String,
    val role: AxsRole? = null,
    val serial: Long? = null,
    val battery: AxsBattery? = null,
    val batteryTimeMs: Long? = null,
) {
    val label: String get() = (role ?: AxsRole.OTHER).label
}

/**
 * Sammelt die Werbepakete je BLE-Adresse. Rahmen ohne Seriennummer (nur Akku) werden über die
 * Adresse dem Teil zugeordnet, Rolle und Seriennummer bleiben vom letzten vollständigen Rahmen.
 */
class AxsBatteryBook(initial: List<AxsComponent> = emptyList()) {
    private val byAddress = LinkedHashMap<String, AxsComponent>().apply { initial.forEach { put(it.address, it) } }

    val components: List<AxsComponent> get() = byAddress.values.toList()

    /** Ergebnis von [onAdvert]: Hat sich etwas Gespeichertes geändert, und ist ein Teil neu niedrig? */
    data class Update(val changed: Boolean, val newlyLow: AxsComponent?)

    fun onAdvert(address: String, advert: AxsAdvert, nowMs: Long): Update {
        val old = byAddress[address] ?: AxsComponent(address)
        val new = old.copy(
            role = advert.role ?: old.role,
            serial = advert.serial ?: old.serial,
            battery = advert.battery ?: old.battery,
            batteryTimeMs = if (advert.battery != null) nowMs else old.batteryTimeMs,
        )
        byAddress[address] = new
        val changed = new.copy(batteryTimeMs = null) != old.copy(batteryTimeMs = null)
        return Update(changed, new.takeIf { isLow(it) && !isLow(old) })
    }

    /**
     * Wert für das Feld „AXS-Akku“: das Schaltwerk, sonst das Teil mit dem schlechtesten Zustand.
     * `null` ohne Akkumeldung.
     */
    fun fieldReading(): AxsComponent? {
        val withBattery = byAddress.values.filter { it.battery != null }
        return withBattery.firstOrNull { it.role == AxsRole.REAR_DERAILLEUR }
            ?: withBattery.minByOrNull { it.battery?.status?.ordinal ?: Int.MAX_VALUE }
    }

    companion object {
        fun isLow(c: AxsComponent): Boolean = c.battery?.status.let { it == AxsBatteryStatus.LOW || it == AxsBatteryStatus.CRITICAL }

        /** Eine Zeile je Teil zum Speichern: `adresse;rolle;serie;mV;status;prozent;zeit` (leer = fehlt). */
        fun encode(list: List<AxsComponent>): String = list.joinToString("\n") { c ->
            listOf(
                c.address, c.role?.name, c.serial, c.battery?.millivolts, c.battery?.reportedStatus?.name,
                c.battery?.percent, c.batteryTimeMs,
            ).joinToString(";") { it?.toString() ?: "" }
        }

        fun decode(text: String): List<AxsComponent> = text.lines().mapNotNull { line ->
            val p = line.split(";")
            if (p.size != 7 || p[0].isBlank()) return@mapNotNull null
            val battery = p[3].toIntOrNull()?.let { mv ->
                AxsBattery(mv, AxsBatteryStatus.entries.firstOrNull { it.name == p[4] }, p[5].toIntOrNull())
            }
            AxsComponent(
                address = p[0],
                role = AxsRole.entries.firstOrNull { it.name == p[1] },
                serial = p[2].toLongOrNull(),
                battery = battery,
                batteryTimeMs = p[6].toLongOrNull(),
            )
        }
    }
}
