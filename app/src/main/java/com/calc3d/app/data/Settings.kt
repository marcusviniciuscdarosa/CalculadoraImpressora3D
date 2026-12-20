package com.calc3d.app.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.calc3d.app.domain.CostParams
import com.calc3d.app.domain.DiscountTier
import com.calc3d.app.domain.MercadoLivreConfig
import com.calc3d.app.domain.RoundingRule
import com.calc3d.app.domain.ShopeeConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString

@Serializable
data class PrinterPreset(val name: String, val watts: Double)

val DefaultPrinters = listOf(
    PrinterPreset("Bambu Lab A1 Mini", 170.0),
    PrinterPreset("Bambu Lab A1", 220.0),
    PrinterPreset("Bambu Lab P1S", 350.0),
    PrinterPreset("Bambu Lab X1 Carbon", 350.0),
    PrinterPreset("Creality Ender 3 / V2 / S1", 120.0),
    PrinterPreset("Creality CR-10 / CR-10S", 270.0),
    PrinterPreset("Creality K1 Max", 350.0),
    PrinterPreset("Prusa MK4 / MK3S+", 180.0),
    PrinterPreset("Prusa XL", 250.0),
)

@Serializable
data class MaterialPreset(val name: String, val pricePerKg: Double)

val DefaultMaterials = listOf(
    MaterialPreset("PLA", 90.0), MaterialPreset("PETG", 90.0), MaterialPreset("ABS", 100.0),
    MaterialPreset("TPU", 160.0), MaterialPreset("ASA", 130.0), MaterialPreset("Nylon", 200.0),
)

@Serializable
data class AppSettings(
    val params: CostParams = CostParams(),
    val printerName: String = "Bambu Lab A1",
    val printerPricePaid: Double = 4000.0,
    val printerLifetimeHours: Double = 3000.0,
    val defaultMaterial: String = "PLA",
    val rounding: RoundingRule = RoundingRule.NONE,
    val discountTiers: List<DiscountTier> = listOf(DiscountTier(10, 0.05), DiscountTier(25, 0.10), DiscountTier(50, 0.15)),
    val businessName: String = "",
    val businessPhone: String = "",
    val businessInstagram: String = "",
    val quoteFooter: String = "Orçamento válido por 7 dias. Prazo de produção a combinar.",
    val shopeeEnabled: Boolean = false,
    val shopee: ShopeeConfig = ShopeeConfig(),
    val mercadoLivreEnabled: Boolean = false,
    val mercadoLivre: MercadoLivreConfig = MercadoLivreConfig(),
    /** Lucro desejado nos marketplaces; null = usa a margem da calculadora. */
    val marketplaceProfit: Double? = null,
    /** URI (Storage Access Framework) do arquivo de backup no Google Drive. */
    val backupUri: String = "",
    val backupFileLabel: String = "",
    /** Conta Google informada para o backup (só para exibir). */
    val backupAccount: String = "",
    val autoBackup: Boolean = true,
    val lastBackupAt: Long = 0,
    val lastBackupError: String = "",
    val themeMode: Int = 0, // 0 sistema, 1 claro, 2 escuro
    val dynamicColor: Boolean = true,
    val seeded: Boolean = false,
    /** Página "Minhas coleções" do MakerWorld, para sincronizar também coleções novas. */
    val makerWorldProfileUrl: String = "",
)

private val Context.dataStore by preferencesDataStore("settings")
private val KEY = stringPreferencesKey("app_settings")

class SettingsRepository(private val ctx: Context) {
    val flow: Flow<AppSettings> = ctx.dataStore.data.map { prefs ->
        prefs[KEY]?.let { runCatching { AppJson.decodeFromString<AppSettings>(it) }.getOrNull() } ?: AppSettings()
    }

    suspend fun current(): AppSettings = flow.first()

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        ctx.dataStore.edit { prefs ->
            val cur = prefs[KEY]?.let { runCatching { AppJson.decodeFromString<AppSettings>(it) }.getOrNull() } ?: AppSettings()
            prefs[KEY] = AppJson.encodeToString(transform(cur))
        }
    }

    suspend fun replace(s: AppSettings) = update { s }
}
