// All Compose screens: team (list / offline radar), alert flow (on my way, arrival, closing),
// day summary, settings and first-launch guide. Pictograms keep text to a minimum.
package tn.sanad.cheffe

import android.app.Activity
import android.app.KeyguardManager
import android.content.Context
import android.content.Intent
import android.graphics.Paint
import android.graphics.Typeface
import android.location.Location
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

private val Fond = Color(0xFFF4F7F2)
private val VertFonce = Color(0xFF2E5E3A)
private val Vert = Color(0xFF3B6D11)
private val VertTexte = Color(0xFF27500A)
private val VertClair = Color(0xFFEAF3DE)
private val VertPale = Color(0xFFC0DD97)
private val Rouge = Color(0xFFA32D2D)
private val RougeFonce = Color(0xFF791F1F)
private val RougeClair = Color(0xFFFCEBEB)
private val RougePale = Color(0xFFF7C1C1)
private val Ambre = Color(0xFF854F0B)
private val AmbreFonce = Color(0xFF633806)
private val AmbreClair = Color(0xFFFAEEDA)
private val AmbrePale = Color(0xFFF3D9AE)
private val Gris = Color(0xFF5F5E5A)
private val GrisFonce = Color(0xFF444441)
private val GrisClair = Color(0xFFECEAE4)
private val Texte = Color(0xFF1F2A2E)
private val TexteSecondaire = Color(0xFF4A5A4E)
private val Bordure = Color(0xFFDDE3D8)
private val Blanc = Color.White

private val CouleursCeintures = listOf(
    Color(0xFF378ADD), Color(0xFF7F77DD), Color(0xFFD85A30), Color(0xFFD4537E),
    Color(0xFF1D9E75), Color(0xFFB07A10), Color(0xFF8B5A2B), Color(0xFF5F5E5A),
)

fun couleurCeinture(id: Int, test: Boolean = false): Color =
    if (test || id <= 0) Gris else CouleursCeintures[indexCouleur(id)]

@Composable
fun AvecLangue(contenu: @Composable () -> Unit) {
    val langue by Textes.langue.collectAsState()
    val sens = if (langue == Langue.FR) LayoutDirection.Ltr else LayoutDirection.Rtl
    CompositionLocalProvider(LocalLayoutDirection provides sens) {
        key(langue) { contenu() }
    }
}

fun alertesActives(liste: List<Alerte>): List<Alerte> =
    liste.filter { it.active }.sortedWith(compareBy<Alerte>({ !it.sonne }, { it.debut }))

@Composable
fun Application() {
    val alertes by Equipe.alertes.collectAsState()
    val actives = alertesActives(alertes)
    val premierFait by Textes.premierLancementFait.collectAsState()
    var onglet by remember { mutableIntStateOf(0) }

    Surface(Modifier.fillMaxSize(), color = Fond) {
        when {
            actives.isNotEmpty() -> EcranAlertes(actives)
            !premierFait -> EcranPremierLancement()
            else -> Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Box(Modifier.weight(1f)) {
                    when (onglet) {
                        0 -> EcranEquipe()
                        1 -> EcranJournee()
                        else -> EcranReglages()
                    }
                }
                BarreOnglets(onglet) { onglet = it }
            }
        }
    }
}

@Composable
fun BarreOnglets(actif: Int, choisir: (Int) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Blanc).padding(top = 6.dp, bottom = 6.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
    ) {
        val onglets = listOf(Picto.EQUIPE to "onglet_equipe", Picto.HORLOGE to "onglet_bilan", Picto.REGLAGES to "onglet_reglages")
        onglets.forEachIndexed { i, (picto, cle) ->
            val couleur = if (i == actif) VertFonce else Gris
            Column(
                Modifier.heightIn(min = 52.dp).width(96.dp).clickable { choisir(i) }.padding(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Pictogramme(picto, couleur, 24.dp)
                Text(t(cle), color = couleur, fontSize = 12.sp,
                    fontWeight = if (i == actif) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
fun EcranEquipe() {
    val ouvrieres by Equipe.ouvrieres.collectAsState()
    val relais by Equipe.relaisConnecte.collectAsState()
    val lora by Equipe.loraRelais.collectAsState()
    val maPosition by Equipe.maPosition.collectAsState()
    val maintenant = horloge()
    var vueRadar by remember { mutableStateOf(false) }
    var choisie by remember { mutableStateOf<Int?>(null) }

    fun rang(o: Ouvriere): Int = when {
        o.etat == EtatOuvriere.ALERTE -> 0
        maintenant - o.dernierSignal > Equipe.SANS_NOUVELLES_MS -> 1
        o.etat == EtatOuvriere.PENCHEE -> 2
        else -> 3
    }
    val liste = ouvrieres.values.sortedWith(compareBy<Ouvriere>({ rang(it) }, { it.id }))
    val perdues = liste.count { rang(it) == 1 }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
        EnTete(relais, lora == false, ouvrieres.size)
        if (!relais) {
            CarteRelaisPerdu(maintenant)
        } else {
            CarteEtatGeneral(ouvrieres.isEmpty(), perdues)
        }
        for (o in liste.filter { it.etat == EtatOuvriere.PENCHEE }) {
            CartePause(o.id)
        }
        Segment(vueRadar) { vueRadar = it }

        if (ouvrieres.isEmpty()) {
            Text(t("aucune_ouvriere"), color = TexteSecondaire, fontSize = 14.sp,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp))
        } else if (vueRadar) {
            RadarEquipe(liste, maPosition, maintenant)
        } else {
            Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (o in liste) {
                    LigneOuvriere(o, maPosition, maintenant, ouverte = choisie == o.id) {
                        choisie = if (choisie == o.id) null else o.id
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
fun EnTete(relais: Boolean, simulation: Boolean, nombre: Int) {
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(40.dp).background(VertFonce, RoundedCornerShape(10.dp)), contentAlignment = Alignment.Center) {
            Text("سند", color = Blanc, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text("Sanad Cheffe", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = Texte)
            Text(t("nb_ceintures", nombre), fontSize = 12.sp, color = TexteSecondaire)
        }
        val (texte, fond, couleur) = when {
            !relais -> Triple(t("relais_absent_court"), AmbreClair, AmbreFonce)
            simulation -> Triple(t("relais_simulation_court"), GrisClair, GrisFonce)
            else -> Triple(t("relais_ok"), VertClair, VertTexte)
        }
        Row(
            Modifier.background(fond, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(8.dp).background(couleur, CircleShape))
            Spacer(Modifier.width(6.dp))
            Text(texte, color = couleur, fontSize = 12.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
fun CarteEtatGeneral(vide: Boolean, perdues: Int) {
    val pulsation = rememberPulsation()
    val (fond, titre, sousTitre, picto) = when {
        vide -> Quadruple(Gris, t("attente_ceintures"), t("attente_ceintures_texte"), Picto.HORLOGE)
        perdues > 0 -> Quadruple(Ambre, t("a_surveiller"), t("sans_nouvelles_nb", perdues), Picto.HORLOGE)
        else -> Quadruple(VertFonce, t("tout_va_bien"), t("tout_va_bien_texte"), Picto.COCHE)
    }
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
            .background(fond, RoundedCornerShape(20.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(52.dp).scale(pulsation).background(Blanc.copy(alpha = 0.18f), CircleShape),
            contentAlignment = Alignment.Center,
        ) { Pictogramme(picto, Blanc, 32.dp, epaisseur = 3f) }
        Spacer(Modifier.width(14.dp))
        Column {
            Text(titre, color = Blanc, fontSize = 24.sp, fontWeight = FontWeight.Bold)
            Text(sousTitre, color = Blanc.copy(alpha = 0.9f), fontSize = 13.sp)
        }
    }
}

@Composable
fun CarteRelaisPerdu(maintenant: Long) {
    val context = LocalContext.current
    val dejaConnecte = Equipe.relaisDejaConnecte
    val fond = if (dejaConnecte) AmbreFonce else Gris
    Column(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
            .background(fond, RoundedCornerShape(20.dp)).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(52.dp).scale(rememberPulsation()).background(Blanc.copy(alpha = 0.18f), CircleShape),
                contentAlignment = Alignment.Center) { Pictogramme(Picto.RADIO, Blanc, 30.dp) }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(t(if (dejaConnecte) "relais_perdu_titre" else "relais_cherche_titre"),
                    color = Blanc, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                if (dejaConnecte) {
                    Text(t("relais_perdu_depuis", dureeTexte(maintenant - Equipe.relaisChangeA)),
                        color = Blanc.copy(alpha = 0.9f), fontSize = 13.sp)
                }
            }
        }
        EtapeNumero(1, t("relais_etape_1"))
        EtapeNumero(2, t("relais_etape_2"))
        if (!Permissions.bluetoothActive(context)) {
            EtapeNumero(3, t("relais_etape_bt"))
        }
        Button(
            onClick = {
                if (!Permissions.bluetoothActive(context)) Permissions.ouvrirReglagesBluetooth(context)
                else SanadService.demarrer(context)
            },
            colors = ButtonDefaults.buttonColors(containerColor = Blanc, contentColor = fond),
            modifier = Modifier.fillMaxWidth().height(52.dp),
            shape = RoundedCornerShape(16.dp),
        ) { Text(t("reessayer"), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
        if (dejaConnecte) Text(t("relais_sonne_seul"), color = Blanc.copy(alpha = 0.9f), fontSize = 13.sp)
    }
}

@Composable
fun EtapeNumero(n: Int, texte: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(30.dp).background(Blanc, CircleShape), contentAlignment = Alignment.Center) {
            Text("$n", color = AmbreFonce, fontWeight = FontWeight.Bold)
        }
        Spacer(Modifier.width(12.dp))
        Text(texte, color = Blanc, fontSize = 15.sp)
    }
}

@Composable
fun CartePause(id: Int) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 4.dp).fillMaxWidth()
            .background(AmbreClair, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(36.dp).background(AmbrePale, CircleShape), contentAlignment = Alignment.Center) {
            Pictogramme(Picto.PENCHEE, Ambre, 22.dp)
        }
        Spacer(Modifier.width(12.dp))
        Text(t("besoin_pause", nomOuvriere(id)), color = AmbreFonce, fontSize = 14.sp)
    }
}

@Composable
fun Segment(radar: Boolean, choisir: (Boolean) -> Unit) {
    Row(
        Modifier.padding(horizontal = 16.dp, vertical = 10.dp).fillMaxWidth()
            .background(Color(0xFFE4EADF), RoundedCornerShape(14.dp)).padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        for ((valeur, cle, picto) in listOf(Triple(false, "vue_liste", Picto.EQUIPE), Triple(true, "vue_radar", Picto.RADAR))) {
            val actif = valeur == radar
            Row(
                Modifier.weight(1f).heightIn(min = 42.dp)
                    .background(if (actif) Blanc else Color.Transparent, RoundedCornerShape(10.dp))
                    .clickable { choisir(valeur) },
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Pictogramme(picto, if (actif) Texte else TexteSecondaire, 18.dp)
                Spacer(Modifier.width(6.dp))
                Text(t(cle), fontSize = 14.sp, color = if (actif) Texte else TexteSecondaire,
                    fontWeight = if (actif) FontWeight.Bold else FontWeight.Normal)
            }
        }
    }
}

@Composable
fun LigneOuvriere(o: Ouvriere, maPosition: Location?, maintenant: Long, ouverte: Boolean, onClic: () -> Unit) {
    val context = LocalContext.current
    val perdue = maintenant - o.dernierSignal > Equipe.SANS_NOUVELLES_MS
    val enAlerte = o.etat == EtatOuvriere.ALERTE
    val (texteEtat, couleur, picto) = when {
        enAlerte -> Triple(t("etat_alerte"), Rouge, Picto.CHUTE)
        perdue -> Triple(t("etat_perdue_depuis", dureeTexte(maintenant - o.dernierSignal)), Gris, Picto.HORLOGE)
        o.etat == EtatOuvriere.PENCHEE -> Triple(t("etat_penchee"), Ambre, Picto.PENCHEE)
        else -> Triple(t("etat_ok_vue", dureeTexte(maintenant - o.dernierSignal)), Vert, Picto.COCHE)
    }
    val distance = distanceEtCap(maPosition, o.lat, o.lon)?.first

    Column(
        Modifier.fillMaxWidth()
            .background(Blanc, RoundedCornerShape(14.dp))
            .then(if (enAlerte) Modifier.border(2.dp, Rouge, RoundedCornerShape(14.dp)) else Modifier)
            .clickable { onClic() }.padding(horizontal = 14.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PastilleCeinture(o.id, 40.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(nomOuvriere(o.id), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Texte)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Pictogramme(picto, couleur, 16.dp, epaisseur = 2.4f)
                    Spacer(Modifier.width(6.dp))
                    Text(texteEtat, fontSize = 13.sp, color = couleur)
                }
            }
            Text(if (distance != null) "≈ " + metresTexte(distance) else "?", fontSize = 13.sp, color = TexteSecondaire)
        }
        if (ouverte) {
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = {
                    Equipe.faireSonner(o.id)
                    Toast.makeText(context, t("balise_bipe", nomOuvriere(o.id)), Toast.LENGTH_SHORT).show()
                }) { Text(t("faire_sonner"), color = VertFonce) }
                if (o.lat != null && o.lon != null) {
                    OutlinedButton(onClick = { ouvrirCarte(context, o.lat, o.lon, o.id) }) {
                        Text(t("carte"), color = VertFonce)
                    }
                }
            }
        }
    }
}

@Composable
fun RadarEquipe(liste: List<Ouvriere>, maPosition: Location?, maintenant: Long) {
    val avecPosition = liste.filter { it.lat != null && it.lon != null }
    val sansPosition = liste.filter { it.lat == null || it.lon == null }
    Column(Modifier.padding(horizontal = 16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Radar(
            points = avecPosition.map {
                PointRadar(it.id, it.lat!!, it.lon!!, enAlerte = it.etat == EtatOuvriere.ALERTE,
                    pale = maintenant - it.dernierSignal > Equipe.SANS_NOUVELLES_MS)
            },
            moi = maPosition,
            taille = 320.dp,
        )
        Spacer(Modifier.height(10.dp))
        for (o in sansPosition) {
            Row(
                Modifier.fillMaxWidth().padding(vertical = 3.dp).background(GrisClair, RoundedCornerShape(14.dp)).padding(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                PastilleCeinture(o.id, 28.dp)
                Spacer(Modifier.width(10.dp))
                Text(t("position_inconnue_ceinture", nomOuvriere(o.id)), fontSize = 13.sp, color = GrisFonce)
            }
        }
        Text(t("radar_legende"), fontSize = 12.sp, color = TexteSecondaire, textAlign = TextAlign.Center,
            modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
fun EcranAlertes(actives: List<Alerte>) {
    var choix by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    val courante = actives.firstOrNull { Pair(it.id, it.n) == choix } ?: actives.first()
    BackHandler(enabled = true) { }
    Column(Modifier.fillMaxSize().background(if (courante.vueA == null) Rouge else Fond)) {
        if (actives.size > 1) {
            Row(
                Modifier.fillMaxWidth().background(RougeFonce).safeDrawingPadding().padding(8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(t("alertes_nb", actives.size), color = Blanc, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                for (a in actives.take(4)) {
                    val estCourante = a === courante
                    Row(
                        Modifier.background(if (estCourante) Blanc else Color.Transparent, RoundedCornerShape(50))
                            .border(1.dp, Blanc, RoundedCornerShape(50))
                            .clickable { choix = Pair(a.id, a.n) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PastilleCeinture(a.id, 20.dp, a.test)
                        Spacer(Modifier.width(4.dp))
                        Text(if (a.type == "SOS") "SOS" else t("chute_court"), fontSize = 12.sp,
                            color = if (estCourante) Rouge else Blanc, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
        key(courante.id, courante.n, courante.test) {
            EcranAlerte(courante, Modifier.weight(1f))
        }
    }
}

class InfosAlerte(
    val lat: Double?, val lon: Double?,
    val positionAncienne: Boolean,
    val ageSansPosition: Long?,
    val distance: Float?, val cap: Float?,
)

@Composable
private fun infosAlerte(a: Alerte, maintenant: Long): InfosAlerte {
    val maPosition by Equipe.maPosition.collectAsState()
    val ouvrieres by Equipe.ouvrieres.collectAsState()
    val o = ouvrieres[a.id]
    val lat = a.lat ?: if (!a.test) o?.lat else null
    val lon = a.lon ?: if (!a.test) o?.lon else null
    val ancienne = a.lat == null && lat != null
    val age = if (ancienne && o != null && o.positionA > 0) maintenant - o.positionA else null
    val dc = distanceEtCap(maPosition, lat, lon)
    return InfosAlerte(lat, lon, ancienne, age, dc?.first, dc?.second)
}

@Composable
fun EcranAlerte(a: Alerte, modifier: Modifier = Modifier) {
    var etape by remember { mutableStateOf("route") }
    if (a.vueA == null) {
        AlerteQuiSonne(a, modifier)
    } else {
        BackHandler(enabled = etape != "route") { etape = "route" }
        when (etape) {
            "arrivee" -> EtapeArrivee(a, modifier) { etape = it }
            "fermer" -> EtapeFermer(a, modifier) { etape = it }
            else -> EtapeEnRoute(a, modifier) { etape = it }
        }
    }
}

@Composable
fun AlerteQuiSonne(a: Alerte, modifier: Modifier) {
    val context = LocalContext.current
    val maintenant = horloge()
    val infos = infosAlerte(a, maintenant)
    val voix by Voix.active.collectAsState()
    val sos = a.type == "SOS"

    Column(
        modifier.fillMaxWidth().background(Rouge).safeDrawingPadding().padding(horizontal = 22.dp, vertical = 16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Column(
            Modifier.weight(1f).verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                (if (voix) t("annonce_vocale") + " · " else "") + t("il_y_a", dureeTexte(maintenant - a.debut)),
                color = Blanc, fontSize = 13.sp, fontWeight = FontWeight.Medium,
                modifier = Modifier.background(RougeFonce, RoundedCornerShape(50)).padding(horizontal = 12.dp, vertical = 6.dp),
            )
            PictogrammeAlerte(a)
            Text(t(if (sos) "titre_sos" else "titre_chute"), color = Blanc, fontSize = 38.sp,
                fontWeight = FontWeight.Bold, textAlign = TextAlign.Center, lineHeight = 42.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                PastilleCeinture(a.id, 34.dp, a.test)
                Spacer(Modifier.width(10.dp))
                Text(nomOuvriere(a.id, a.test), color = Blanc, fontSize = 22.sp, fontWeight = FontWeight.Medium)
            }
            CartePosition(infos, maintenant)
        }
        Spacer(Modifier.height(12.dp))
        val blanc = ButtonDefaults.buttonColors(containerColor = Blanc, contentColor = Rouge)
        if (infos.lat == null && !a.test) {
            Button(
                onClick = { sonner(context, a.id) }, colors = blanc,
                modifier = Modifier.fillMaxWidth().height(64.dp), shape = RoundedCornerShape(18.dp),
            ) { Text(t("faire_sonner_ceinture"), fontSize = 19.sp, fontWeight = FontWeight.Bold) }
            Text(t("suivez_le_son"), color = Blanc, fontSize = 13.sp, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                BoutonContour(t("jy_vais"), Blanc, Modifier.weight(1f)) { Equipe.jyVais(a) }
                BoutonContour(t("appeler_190"), Blanc, Modifier.weight(1f)) { appeler190(context) }
            }
        } else {
            Button(
                onClick = { Equipe.jyVais(a) }, colors = blanc,
                modifier = Modifier.fillMaxWidth().height(64.dp), shape = RoundedCornerShape(18.dp),
            ) { Text(t("jy_vais"), fontSize = 21.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (!a.test) BoutonContour(t("faire_sonner"), Blanc, Modifier.weight(1f)) { sonner(context, a.id) }
                BoutonContour(t("appeler_190"), Blanc, Modifier.weight(1f)) { appeler190(context) }
            }
        }
    }
}

@Composable
fun PictogrammeAlerte(a: Alerte) {
    val pulsation = rememberPulsation()
    val onde = rememberOnde()
    val couleur = couleurCeinture(a.id, a.test)
    Box(Modifier.size(124.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f * (0.85f + 0.5f * onde)
            drawCircle(RougePale.copy(alpha = (1f - onde) * 0.8f), radius = min(r, size.minDimension / 2f),
                style = Stroke(width = 4.dp.toPx()))
        }
        Box(
            Modifier.size(104.dp).scale(pulsation).background(Blanc, CircleShape).padding(5.dp)
                .background(couleur, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            if (a.type == "SOS") Text("SOS", color = Blanc, fontSize = 28.sp, fontWeight = FontWeight.Bold)
            else Pictogramme(Picto.CHUTE, Blanc, 58.dp)
        }
    }
}

@Composable
fun CartePosition(infos: InfosAlerte, maintenant: Long) {
    Row(
        Modifier.fillMaxWidth().background(Blanc, RoundedCornerShape(20.dp)).padding(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (infos.distance != null && infos.cap != null) {
            FlecheNord(infos.cap, 90.dp, Rouge)
            Spacer(Modifier.width(14.dp))
            Column {
                Text("≈ " + metresTexte(infos.distance), color = Rouge, fontSize = 36.sp, fontWeight = FontWeight.Bold)
                Text(directionTexte(infos.cap) + " · " + t("a_10_m_pres"), color = RougeFonce, fontSize = 14.sp)
                if (infos.positionAncienne) {
                    Text(
                        if (infos.ageSansPosition != null) t("derniere_position_il_y_a", dureeTexte(infos.ageSansPosition))
                        else t("position_ancienne"),
                        color = RougeFonce, fontSize = 12.sp,
                    )
                }
            }
        } else if (infos.lat != null) {
            Text(t("attente_position"), color = RougeFonce, fontSize = 15.sp)
        } else {
            Box(Modifier.size(48.dp).background(RougeClair, CircleShape), contentAlignment = Alignment.Center) {
                Pictogramme(Picto.SANS_GPS, Rouge, 26.dp)
            }
            Spacer(Modifier.width(12.dp))
            Column {
                Text(t("position_inconnue_titre"), color = RougeFonce, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(t("position_inconnue_texte"), color = RougeFonce, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun EtapeEnRoute(a: Alerte, modifier: Modifier, aller: (String) -> Unit) {
    val context = LocalContext.current
    val maintenant = horloge()
    val infos = infosAlerte(a, maintenant)
    val maPosition by Equipe.maPosition.collectAsState()
    val ouvrieres by Equipe.ouvrieres.collectAsState()

    Column(modifier.fillMaxWidth().background(Fond).safeDrawingPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PastilleCeinture(a.id, 28.dp, a.test)
                Spacer(Modifier.width(8.dp))
                Text(t(if (a.type == "SOS") "sos" else "chute_court") + " · " + nomOuvriere(a.id, a.test),
                    color = Rouge, fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                a.vueA?.let { Text(t("partie_il_y_a", dureeTexte(maintenant - it)), color = TexteSecondaire, fontSize = 13.sp) }
            }
            Text(t("en_route_titre"), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Texte)
            if (!a.test) {
                Row(
                    Modifier.fillMaxWidth().background(VertClair, RoundedCornerShape(14.dp)).padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(Modifier.size(34.dp).background(Vert, CircleShape), contentAlignment = Alignment.Center) {
                        Pictogramme(Picto.SON, Blanc, 18.dp)
                    }
                    Spacer(Modifier.width(12.dp))
                    Text(t("elle_est_prevenue"), color = VertTexte, fontSize = 14.sp)
                }
            }
            if (infos.lat != null && infos.lon != null) {
                val autres: List<PointRadar> = if (a.test) emptyList() else ouvrieres.values
                    .filter { it.id != a.id && it.lat != null && it.lon != null }
                    .map { PointRadar(it.id, it.lat!!, it.lon!!, enAlerte = false, pale = true) }
                Radar(
                    points = autres + PointRadar(a.id, infos.lat, infos.lon, enAlerte = true, pale = false, test = a.test),
                    moi = maPosition,
                    taille = 290.dp,
                    ligneVers = a.id,
                    modifier = Modifier.align(Alignment.CenterHorizontally),
                )
                if (infos.distance != null && infos.cap != null) {
                    Text("≈ " + metresTexte(infos.distance) + " · " + directionTexte(infos.cap),
                        fontSize = 20.sp, fontWeight = FontWeight.Bold, color = VertFonce,
                        textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
                }
                Text(t("radar_legende_route"), fontSize = 12.sp, color = TexteSecondaire,
                    textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth())
            } else {
                Row(
                    Modifier.fillMaxWidth().background(Blanc, RoundedCornerShape(16.dp)).padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Pictogramme(Picto.SANS_GPS, Rouge, 26.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(t("position_inconnue_texte"), color = Texte, fontSize = 14.sp)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { aller("arrivee") },
            colors = ButtonDefaults.buttonColors(containerColor = VertFonce, contentColor = Blanc),
            modifier = Modifier.fillMaxWidth().height(64.dp), shape = RoundedCornerShape(18.dp),
        ) { Text(t("je_suis_arrivee"), fontSize = 19.sp, fontWeight = FontWeight.Bold) }
        Spacer(Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (!a.test) BoutonContour(t("sonner_court"), VertFonce, Modifier.weight(1f)) { sonner(context, a.id) }
            if (infos.lat != null && infos.lon != null) {
                BoutonContour(t("carte"), VertFonce, Modifier.weight(1f)) { ouvrirCarte(context, infos.lat, infos.lon, a.id) }
            }
            BoutonContour(t("fermer_court"), GrisFonce, Modifier.weight(1f)) { aller("fermer") }
        }
    }
}

@Composable
fun EtapeArrivee(a: Alerte, modifier: Modifier, aller: (String) -> Unit) {
    val context = LocalContext.current
    val infos = infosAlerte(a, horloge())
    Column(
        modifier.fillMaxWidth().background(Fond).safeDrawingPadding()
            .verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        TextButton(onClick = { aller("route") }) { Text("‹ " + t("retour"), color = VertFonce, fontSize = 15.sp) }
        Row(verticalAlignment = Alignment.CenterVertically) {
            PastilleCeinture(a.id, 28.dp, a.test)
            Spacer(Modifier.width(8.dp))
            Text(nomOuvriere(a.id, a.test), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GrisFonce)
        }
        Text(t("comment_va_t_elle"), fontSize = 28.sp, fontWeight = FontWeight.Bold, color = Texte)
        ChoixGrand(t("etat_va_bien"), Picto.COCHE, VertClair, Vert, VertPale) {
            Equipe.fermer(a, infos.distance, null, "va_bien")
        }
        ChoixGrand(t("etat_blessee_legere"), Picto.PANSEMENT, AmbreClair, Ambre, AmbrePale) {
            Equipe.fermer(a, infos.distance, null, "blessee_legere")
        }
        ChoixGrand(t("etat_blessee"), Picto.CROIX, RougeClair, Rouge, Color(0xFFF09595)) {
            Equipe.fermer(a, infos.distance, null, "blessee")
            appeler190(context)
        }
        Button(
            onClick = { appeler190(context) },
            colors = ButtonDefaults.buttonColors(containerColor = Rouge, contentColor = Blanc),
            modifier = Modifier.fillMaxWidth().height(58.dp), shape = RoundedCornerShape(18.dp),
        ) { Text(t("appeler_190_samu"), fontSize = 17.sp, fontWeight = FontWeight.Bold) }
        if (infos.distance != null && infos.distance > Equipe.DISTANCE_ARRIVEE_M) {
            Text(t("gps_se_trompe", metresTexte(infos.distance)), fontSize = 13.sp, color = TexteSecondaire,
                modifier = Modifier.background(Blanc, RoundedCornerShape(14.dp)).padding(12.dp))
        }
    }
}

@Composable
fun ChoixGrand(texte: String, picto: Picto, fondIcone: Color, couleur: Color, bord: Color, action: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 64.dp)
            .background(Blanc, RoundedCornerShape(18.dp)).border(2.dp, bord, RoundedCornerShape(18.dp))
            .clickable { action() }.padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(46.dp).background(fondIcone, CircleShape), contentAlignment = Alignment.Center) {
            Pictogramme(picto, couleur, 26.dp, epaisseur = 2.4f)
        }
        Spacer(Modifier.width(14.dp))
        Text(texte, fontSize = 17.sp, fontWeight = FontWeight.Bold, color = Texte)
    }
}

@Composable
fun EtapeFermer(a: Alerte, modifier: Modifier, aller: (String) -> Unit) {
    val infos = infosAlerte(a, horloge())
    var raison by remember { mutableStateOf("raison_signe") }
    Column(modifier.fillMaxWidth().background(Fond).safeDrawingPadding().padding(horizontal = 20.dp, vertical = 16.dp)) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TextButton(onClick = { aller("route") }) { Text("‹ " + t("retour_guidage"), color = VertFonce, fontSize = 15.sp) }
            Row(verticalAlignment = Alignment.CenterVertically) {
                PastilleCeinture(a.id, 28.dp, a.test)
                Spacer(Modifier.width(8.dp))
                Text(nomOuvriere(a.id, a.test), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = GrisFonce)
            }
            Text(t("fermer_sans_titre"), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Texte)
            Text(t("pourquoi"), fontSize = 15.sp, color = TexteSecondaire)
            for ((cle, picto) in listOf("raison_signe" to Picto.MAIN, "raison_fausse" to Picto.CROIX_X, "raison_autre" to Picto.EQUIPE)) {
                val choisie = raison == cle
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp)
                        .background(Blanc, RoundedCornerShape(16.dp))
                        .border(if (choisie) 2.dp else 1.dp, if (choisie) VertFonce else Bordure, RoundedCornerShape(16.dp))
                        .clickable { raison = cle }.padding(horizontal = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = choisie, onClick = { raison = cle },
                        colors = RadioButtonDefaults.colors(selectedColor = VertFonce))
                    Pictogramme(picto, VertFonce, 20.dp)
                    Spacer(Modifier.width(10.dp))
                    Text(t(cle), fontSize = 15.sp, color = Texte)
                }
            }
            Text(t("fermer_note"), fontSize = 13.sp, color = AmbreFonce,
                modifier = Modifier.fillMaxWidth().background(AmbreClair, RoundedCornerShape(14.dp)).padding(12.dp))
        }
        Spacer(Modifier.height(12.dp))
        Button(
            onClick = { Equipe.fermer(a, infos.distance, raison) },
            colors = ButtonDefaults.buttonColors(containerColor = VertFonce, contentColor = Blanc),
            modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(18.dp),
        ) { Text(t("fermer_alerte"), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
    }
}

@Composable
fun BoutonContour(texte: String, couleur: Color, modifier: Modifier = Modifier, action: () -> Unit) {
    OutlinedButton(
        onClick = action,
        modifier = modifier.heightIn(min = 52.dp),
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(2.dp, couleur),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = couleur),
    ) { Text(texte, fontSize = 15.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center) }
}

@Composable
fun EcranJournee() {
    val alertes by Equipe.alertes.collectAsState()
    val ouvrieres by Equipe.ouvrieres.collectAsState()
    val debutJour = remember {
        java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, 0)
            set(java.util.Calendar.MINUTE, 0)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
        }.timeInMillis
    }
    val duJour = alertes.filter { !it.test && it.debut >= debutJour }
    val arrivees = duJour.filter { it.etatOuvriere != null && it.fermeeA != null }
    val tempsArrivee = arrivees.map { it.fermeeA!! - it.debut }
    val blessees = duJour.count { it.etatOuvriere == "blessee" || it.etatOuvriere == "blessee_legere" }
    val penchees = ouvrieres.values.filter { it.etat == EtatOuvriere.PENCHEE }.sortedBy { it.id }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("bilan_titre"), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Texte)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Chiffre("${duJour.size}", t("nb_alertes"), Modifier.weight(1f))
            Chiffre(if (tempsArrivee.isEmpty()) "-" else dureeTexte(tempsArrivee.average().toLong()),
                t("pour_arriver"), Modifier.weight(1f))
            Chiffre("$blessees", t("blessees"), Modifier.weight(1f))
        }

        Text(t("historique"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Texte,
            modifier = Modifier.padding(top = 6.dp))
        val historique = alertes.filter { !it.test }.sortedByDescending { it.debut }.take(30)
        if (historique.isEmpty()) Text(t("pas_historique"), color = TexteSecondaire, fontSize = 14.sp)
        for (a in historique) LigneHistorique(a)

        Text(t("bien_etre"), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Texte,
            modifier = Modifier.padding(top = 6.dp))
        if (penchees.isEmpty()) {
            Row(
                Modifier.fillMaxWidth().background(Blanc, RoundedCornerShape(14.dp)).padding(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Pictogramme(Picto.COCHE, Vert, 20.dp, epaisseur = 2.6f)
                Spacer(Modifier.width(10.dp))
                Text(t("aucune_pause"), fontSize = 14.sp, color = Texte)
            }
        }
        for (o in penchees) CartePauseSansMarge(o.id)
        Row(
            Modifier.fillMaxWidth().background(Color(0xFFE4EADF), RoundedCornerShape(14.dp)).padding(12.dp),
        ) {
            Pictogramme(Picto.CADENAS, Vert, 20.dp)
            Spacer(Modifier.width(10.dp))
            Text(t("vie_privee"), fontSize = 13.sp, color = VertTexte)
        }
    }
}

@Composable
fun CartePauseSansMarge(id: Int) {
    Row(
        Modifier.fillMaxWidth().background(AmbreClair, RoundedCornerShape(14.dp)).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Pictogramme(Picto.PENCHEE, Ambre, 22.dp)
        Spacer(Modifier.width(10.dp))
        Text(t("besoin_pause", nomOuvriere(id)), color = AmbreFonce, fontSize = 14.sp)
    }
}

@Composable
fun LigneHistorique(a: Alerte) {
    val heure = java.text.SimpleDateFormat("dd/MM HH:mm", java.util.Locale.FRANCE).format(java.util.Date(a.debut))
    val titre = heure + " · " + t(if (a.type == "SOS") "sos" else "chute_court")
    val duree = dureeTexte((a.fermeeA ?: a.debut) - a.debut)
    val etatO = a.etatOuvriere
    val raison = a.raison
    val (detail, couleur) = when {
        a.annuleeParOuvriere -> t("h_annulee") to TexteSecondaire
        a.fermeeA == null -> t("h_en_cours") to Rouge
        etatO != null -> t("h_arrivee", duree, t("etat_court_$etatO")) to
            (if (etatO == "va_bien") VertTexte else Rouge)
        raison != null -> t("h_sans_y_aller", t(raison)) to Ambre
        else -> t("h_fermee", duree) to TexteSecondaire
    }
    val aVerifier = a.fermeeA != null && a.raison != null && !a.annuleeParOuvriere
    Row(
        Modifier.fillMaxWidth().background(Blanc, RoundedCornerShape(14.dp))
            .then(if (aVerifier) Modifier.border(2.dp, Color(0xFFE8B27A), RoundedCornerShape(14.dp)) else Modifier)
            .padding(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PastilleCeinture(a.id, 36.dp)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(titre, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Texte)
            Text(detail, fontSize = 13.sp, color = couleur)
        }
    }
}

@Composable
fun Chiffre(valeur: String, titre: String, modifier: Modifier = Modifier) {
    Column(modifier.background(Blanc, RoundedCornerShape(14.dp)).padding(12.dp)) {
        Text(valeur, fontSize = 24.sp, fontWeight = FontWeight.Bold, color = Texte)
        Text(titre, fontSize = 12.sp, color = TexteSecondaire)
    }
}

@Composable
fun EcranReglages() {
    val context = LocalContext.current
    var tic by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            tic++
        }
    }
    val relais by Equipe.relaisConnecte.collectAsState()
    val maPosition by Equipe.maPosition.collectAsState()
    val langue by Textes.langue.collectAsState()
    val voix by Voix.active.collectAsState()
    var demo by remember { mutableStateOf(false) }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("reglages_titre"), fontSize = 26.sp, fontWeight = FontWeight.Bold, color = Texte)

        Row(
            Modifier.fillMaxWidth().background(Color(0xFFE4EADF), RoundedCornerShape(14.dp)).padding(4.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            for ((l, nom) in listOf(Langue.FR to "Français", Langue.AR to "العربية", Langue.TN to "تونسي")) {
                val actif = l == langue
                Box(
                    Modifier.weight(1f).heightIn(min = 44.dp)
                        .background(if (actif) Blanc else Color.Transparent, RoundedCornerShape(10.dp))
                        .clickable { Textes.choisir(context, l) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(nom, fontSize = 15.sp, color = Texte, fontWeight = if (actif) FontWeight.Bold else FontWeight.Normal)
                }
            }
        }

        LigneInterrupteur(t("voix_titre"), t("voix_exemple"), voix) { Voix.choisir(context, it) }

        Column(Modifier.fillMaxWidth().background(Blanc, RoundedCornerShape(14.dp)).padding(12.dp)) {
            Text(t("couleurs_titre"), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Texte)
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                for (id in 1..5) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        PastilleCeinture(id, 34.dp)
                        Text(t("couleur_${indexCouleur(id)}"), fontSize = 11.sp, color = TexteSecondaire)
                    }
                }
            }
        }

        Column(Modifier.fillMaxWidth().background(Blanc, RoundedCornerShape(14.dp)).padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(t("prete_alertes"), fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Texte)
            key(tic) {
                Verification(t("v_bt_actif"), Permissions.bluetoothActive(context)) { Permissions.ouvrirReglagesBluetooth(context) }
                Verification(t("v_bt_autorisation"), Permissions.bluetoothOk(context)) { Permissions.ouvrirReglagesAppli(context) }
                Verification(t("v_position"), Permissions.positionOk(context)) { Permissions.ouvrirReglagesAppli(context) }
                Verification(t("v_notifications"), Permissions.notificationsOk(context)) { Permissions.ouvrirReglagesAppli(context) }
                Verification(t("v_plein_ecran"), Permissions.pleinEcranOk(context)) { Permissions.ouvrirReglagePleinEcran(context) }
                Verification(t("v_batterie"), Permissions.batterieOk(context)) { Permissions.ouvrirReglageBatterie(context) }
            }
            Verification(t("v_relais"), relais, null)
            Verification(t("v_position_tel"), maPosition != null, null)
        }

        LigneInterrupteur(t("mode_demo"), t("mode_demo_explication"), demo) { demo = it }
        if (demo) {
            Button(
                onClick = { Equipe.lancerAlerteTest() },
                colors = ButtonDefaults.buttonColors(containerColor = VertFonce, contentColor = Blanc),
                modifier = Modifier.fillMaxWidth().height(52.dp), shape = RoundedCornerShape(16.dp),
            ) { Text(t("tester_alerte"), fontWeight = FontWeight.Bold) }
            Text(t("tester_explication"), color = TexteSecondaire, fontSize = 13.sp)
            BoutonContour(t("revoir_premier"), GrisFonce, Modifier.fillMaxWidth()) { Textes.recommencerPremierLancement(context) }
        }
    }
}

@Composable
fun LigneInterrupteur(titre: String, sousTitre: String, actif: Boolean, changer: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().background(Blanc, RoundedCornerShape(14.dp)).clickable { changer(!actif) }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(titre, fontSize = 15.sp, fontWeight = FontWeight.Medium, color = Texte)
            Text(sousTitre, fontSize = 12.sp, color = TexteSecondaire)
        }
        Switch(checked = actif, onCheckedChange = changer,
            colors = SwitchDefaults.colors(checkedTrackColor = VertFonce))
    }
}

@Composable
fun Verification(titre: String, ok: Boolean, corriger: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().heightIn(min = 36.dp), verticalAlignment = Alignment.CenterVertically) {
        if (ok) Pictogramme(Picto.COCHE, Vert, 18.dp, epaisseur = 2.6f)
        else Pictogramme(Picto.ATTENTION, Ambre, 18.dp, epaisseur = 2.2f)
        Spacer(Modifier.width(10.dp))
        Text(titre, Modifier.weight(1f), fontSize = 14.sp, color = if (ok) Texte else AmbreFonce)
        if (!ok && corriger != null) {
            Button(
                onClick = corriger,
                colors = ButtonDefaults.buttonColors(containerColor = Ambre, contentColor = Blanc),
                shape = RoundedCornerShape(10.dp),
            ) { Text(t("corriger"), fontSize = 13.sp, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
fun EcranPremierLancement() {
    val context = LocalContext.current
    val relais by Equipe.relaisConnecte.collectAsState()
    var tic by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(2000)
            tic++
        }
    }
    key(tic) {
        val pleinEcran = Permissions.pleinEcranOk(context)
        val etape = when {
            !relais -> 1
            !pleinEcran -> 2
            else -> 3
        }
        Column(
            Modifier.fillMaxSize().background(Fond).safeDrawingPadding().padding(horizontal = 22.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(t("etape_x_sur_3", etape), color = Vert, fontSize = 13.sp, fontWeight = FontWeight.Bold,
                    modifier = Modifier.fillMaxWidth())
                Box(Modifier.size(130.dp).scale(rememberPulsation()).background(VertFonce, CircleShape),
                    contentAlignment = Alignment.Center) {
                    Pictogramme(when (etape) { 1 -> Picto.RADIO; 2 -> Picto.CADENAS; else -> Picto.CLOCHE }, Blanc, 56.dp)
                }
                Text(t("pl_titre_$etape"), fontSize = 25.sp, fontWeight = FontWeight.Bold, color = Texte,
                    textAlign = TextAlign.Center, lineHeight = 30.sp)
                Text(t("pl_texte_$etape"), fontSize = 15.sp, color = TexteSecondaire, textAlign = TextAlign.Center)
                Column(Modifier.fillMaxWidth().background(Blanc, RoundedCornerShape(16.dp)).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    for (i in 1..3) {
                        val fait = i < etape
                        val courant = i == etape
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                Modifier.size(30.dp)
                                    .background(if (fait) Vert else Blanc, CircleShape)
                                    .border(if (courant) 3.dp else 2.dp, if (fait) Vert else if (courant) VertFonce else Color(0xFFA8B3A4), CircleShape),
                                contentAlignment = Alignment.Center,
                            ) { if (fait) Pictogramme(Picto.COCHE, Blanc, 16.dp, epaisseur = 3f) }
                            Spacer(Modifier.width(12.dp))
                            Text(t("pl_etape_$i"), fontSize = 15.sp,
                                fontWeight = if (courant) FontWeight.Bold else FontWeight.Normal,
                                color = if (fait) VertTexte else if (courant) Texte else TexteSecondaire)
                        }
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            val vert = ButtonDefaults.buttonColors(containerColor = VertFonce, contentColor = Blanc)
            when (etape) {
                1 -> Button(
                    onClick = {
                        if (!Permissions.bluetoothActive(context)) Permissions.ouvrirReglagesBluetooth(context)
                        else SanadService.demarrer(context)
                    },
                    colors = vert, modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(18.dp),
                ) { Text(t(if (Permissions.bluetoothActive(context)) "chercher_relais" else "activer_bt"), fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                2 -> Button(
                    onClick = { Permissions.ouvrirReglagePleinEcran(context) },
                    colors = vert, modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(18.dp),
                ) { Text(t("ouvrir_reglage"), fontSize = 17.sp, fontWeight = FontWeight.Bold) }
                else -> Button(
                    onClick = {
                        Textes.finirPremierLancement(context)
                        Equipe.lancerAlerteTest()
                    },
                    colors = vert, modifier = Modifier.fillMaxWidth().height(60.dp), shape = RoundedCornerShape(18.dp),
                ) { Text(t("faire_essai"), fontSize = 17.sp, fontWeight = FontWeight.Bold) }
            }
            TextButton(onClick = { Textes.finirPremierLancement(context) }) {
                Text(t("passer"), color = TexteSecondaire)
            }
        }
    }
}

data class PointRadar(
    val id: Int, val lat: Double, val lon: Double,
    val enAlerte: Boolean, val pale: Boolean, val test: Boolean = false,
)

@Composable
fun Radar(
    points: List<PointRadar>,
    moi: Location?,
    taille: Dp,
    modifier: Modifier = Modifier,
    ligneVers: Int? = null,
) {
    if (moi == null) {
        Box(modifier.size(taille).background(Blanc, CircleShape), contentAlignment = Alignment.Center) {
            Text(t("attente_position"), color = TexteSecondaire, fontSize = 14.sp, textAlign = TextAlign.Center,
                modifier = Modifier.padding(24.dp))
        }
        return
    }
    val onde = rememberOnde()
    val calcules = points.map { p ->
        val r = FloatArray(2)
        Location.distanceBetween(moi.latitude, moi.longitude, p.lat, p.lon, r)
        Triple(p, r[0], r[1])
    }
    val plusLoin = calcules.maxOfOrNull { it.second } ?: 0f
    val echelle = listOf(25f, 50f, 100f, 200f, 500f, 1000f, 2000f, 5000f).firstOrNull { it >= plusLoin * 1.15f } ?: 10000f
    val cercles = listOf(echelle / 4f, echelle / 2f, echelle)
    val ecritureFine = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.LEFT } }
    val ecritureGrasse = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD } }
    val texteVous = t("vous")
    val texteMetres = calcules.associate { it.first.id to "≈ " + metresTexte(it.second) }

    Canvas(modifier.size(taille)) {
        val c = Offset(size.width / 2f, size.height / 2f)
        val rayon = size.minDimension / 2f - 18.dp.toPx()
        drawCircle(Blanc, rayon, c)
        drawCircle(VertPale, rayon, c, style = Stroke(1.5.dp.toPx()))
        val pointilles = PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 4.dp.toPx()))
        ecritureFine.textSize = 10.sp.toPx()
        ecritureFine.color = TexteSecondaire.toArgb()
        for (m in cercles) {
            val r = rayon * m / echelle
            drawCircle(Bordure, r, c, style = Stroke(1.dp.toPx(), pathEffect = pointilles))
            drawContext.canvas.nativeCanvas.drawText(metresTexte(m), c.x + 4.dp.toPx(), c.y - r + 12.dp.toPx(), ecritureFine)
        }
        drawLine(Color(0xFFEEF1EA), Offset(c.x, c.y - rayon), Offset(c.x, c.y + rayon), 1.dp.toPx())
        drawLine(Color(0xFFEEF1EA), Offset(c.x - rayon, c.y), Offset(c.x + rayon, c.y), 1.dp.toPx())
        ecritureGrasse.textSize = 12.sp.toPx()
        ecritureGrasse.color = VertFonce.toArgb()
        drawContext.canvas.nativeCanvas.drawText("N", c.x, 13.dp.toPx(), ecritureGrasse)

        for ((p, distance, cap) in calcules.sortedBy { it.first.enAlerte }) {
            val r = rayon * min(distance, echelle) / echelle
            val a = Math.toRadians(cap.toDouble())
            val pos = Offset(c.x + (r * sin(a)).toFloat(), c.y - (r * cos(a)).toFloat())
            val couleur = couleurCeinture(p.id, p.test)
            if (p.enAlerte) {
                if (ligneVers == p.id) {
                    drawLine(Rouge, c, pos, 2.5.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 5.dp.toPx())))
                }
                drawCircle(Rouge.copy(alpha = 1f - onde), 16.dp.toPx() + 14.dp.toPx() * onde, pos, style = Stroke(3.dp.toPx()))
                drawCircle(couleur, 16.dp.toPx(), pos)
                drawCircle(Rouge, 16.dp.toPx(), pos, style = Stroke(4.dp.toPx()))
                ecritureGrasse.textSize = 14.sp.toPx()
                ecritureGrasse.color = android.graphics.Color.WHITE
                drawContext.canvas.nativeCanvas.drawText(if (p.test) "?" else "${p.id}", pos.x, pos.y + 5.dp.toPx(), ecritureGrasse)
                if (ligneVers == p.id) {
                    ecritureFine.textSize = 13.sp.toPx()
                    ecritureFine.color = Rouge.toArgb()
                    ecritureFine.typeface = Typeface.DEFAULT_BOLD
                    val texte = texteMetres[p.id] ?: ""
                    val x = if (pos.x + 24.dp.toPx() + ecritureFine.measureText(texte) < size.width) pos.x + 24.dp.toPx()
                    else pos.x - 24.dp.toPx() - ecritureFine.measureText(texte)
                    drawContext.canvas.nativeCanvas.drawText(texte, x, pos.y + 5.dp.toPx(), ecritureFine)
                    ecritureFine.typeface = Typeface.DEFAULT
                }
            } else {
                val transparence = if (p.pale) 0.35f else 1f
                drawCircle(couleur.copy(alpha = transparence), 13.dp.toPx(), pos)
                drawCircle(Blanc.copy(alpha = transparence), 13.dp.toPx(), pos, style = Stroke(2.dp.toPx()))
                ecritureGrasse.textSize = 12.sp.toPx()
                ecritureGrasse.color = Blanc.copy(alpha = transparence).toArgb()
                drawContext.canvas.nativeCanvas.drawText("${p.id}", pos.x, pos.y + 4.5.dp.toPx(), ecritureGrasse)
            }
        }
        drawCircle(VertFonce, 11.dp.toPx(), c)
        drawCircle(Blanc, 11.dp.toPx(), c, style = Stroke(3.dp.toPx()))
        ecritureGrasse.textSize = 11.sp.toPx()
        ecritureGrasse.color = VertFonce.toArgb()
        drawContext.canvas.nativeCanvas.drawText(texteVous, c.x, c.y + 28.dp.toPx(), ecritureGrasse)
    }
}

@Composable
fun FlecheNord(cap: Float, taille: Dp, couleur: Color) {
    val ecriture = remember { Paint().apply { isAntiAlias = true; textAlign = Paint.Align.CENTER; typeface = Typeface.DEFAULT_BOLD } }
    Canvas(Modifier.size(taille)) {
        val w = size.width
        val h = size.height
        drawCircle(couleur.copy(alpha = 0.25f), w / 2f - 2.dp.toPx(), style = Stroke(2.dp.toPx()))
        ecriture.textSize = 11.sp.toPx()
        ecriture.color = couleur.toArgb()
        drawContext.canvas.nativeCanvas.drawText("N", w / 2f, 14.dp.toPx(), ecriture)
        rotate(cap) {
            val p = Path().apply {
                moveTo(w * 0.5f, h * 0.2f)
                lineTo(w * 0.68f, h * 0.62f)
                lineTo(w * 0.5f, h * 0.54f)
                lineTo(w * 0.32f, h * 0.62f)
                close()
            }
            drawPath(p, couleur)
        }
    }
}

enum class Picto { COCHE, CHUTE, PENCHEE, HORLOGE, SON, SANS_GPS, RADIO, EQUIPE, RADAR, REGLAGES, MAIN, CROIX_X, CROIX, PANSEMENT, CADENAS, CLOCHE, ATTENTION }

@Composable
fun Pictogramme(picto: Picto, couleur: Color, taille: Dp, epaisseur: Float = 2f) {
    Canvas(Modifier.size(taille)) {
        val k = size.width / 24f
        val trait = Stroke(width = epaisseur * k, cap = StrokeCap.Round, join = StrokeJoin.Round)
        fun ligne(vararg p: Float) {
            val chemin = Path()
            chemin.moveTo(p[0] * k, p[1] * k)
            var i = 2
            while (i + 1 < p.size) {
                chemin.lineTo(p[i] * k, p[i + 1] * k)
                i += 2
            }
            drawPath(chemin, couleur, style = trait)
        }
        fun rond(x: Float, y: Float, r: Float) = drawCircle(couleur, r * k, Offset(x * k, y * k), style = trait)
        fun point(x: Float, y: Float, r: Float) = drawCircle(couleur, r * k, Offset(x * k, y * k))
        when (picto) {
            Picto.COCHE -> ligne(5f, 12f, 10f, 17f, 20f, 7f)
            Picto.CHUTE -> {
                point(17f, 5f, 2.4f); ligne(15f, 8f, 9f, 13f, 5f, 19f); ligne(9f, 13f, 12f, 20f)
                ligne(12.5f, 10f, 17.5f, 12.5f); ligne(3f, 22f, 21f, 22f)
            }
            Picto.PENCHEE -> { point(16f, 5f, 2.4f); ligne(14.5f, 8f, 11f, 9.5f, 8f, 13f, 8.5f, 20f); ligne(12.5f, 9.5f, 14f, 14.5f) }
            Picto.HORLOGE -> { rond(12f, 12f, 9f); ligne(12f, 7f, 12f, 12f, 15f, 14f) }
            Picto.SON -> { ligne(11f, 5f, 6f, 9f, 3f, 9f, 3f, 15f, 6f, 15f, 11f, 19f, 11f, 5f); ligne(16f, 9f, 17.5f, 12f, 16f, 15f); ligne(19f, 6f, 21.5f, 12f, 19f, 18f) }
            Picto.SANS_GPS -> { rond(12f, 10f, 3f); ligne(12f, 21f, 7f, 15f, 6f, 10f); ligne(12f, 21f, 17f, 15f, 18f, 10f); ligne(3f, 3f, 21f, 21f) }
            Picto.RADIO -> { rond(12f, 10f, 2f); ligne(12f, 12f, 12f, 21f); ligne(8f, 21f, 16f, 21f); ligne(8f, 6.5f, 7f, 10f, 8f, 13.5f); ligne(16f, 6.5f, 17f, 10f, 16f, 13.5f); ligne(5f, 4f, 3f, 10f, 5f, 16f); ligne(19f, 4f, 21f, 10f, 19f, 16f) }
            Picto.EQUIPE -> { rond(9f, 8f, 3f); ligne(3f, 20f, 4.5f, 15.5f, 9f, 14f, 13.5f, 15.5f, 15f, 20f); rond(17f, 8f, 2.5f); ligne(17f, 13.5f, 20f, 15f, 21f, 20f) }
            Picto.RADAR -> { rond(12f, 12f, 9f); rond(12f, 12f, 4f); ligne(12f, 3f, 12f, 6f) }
            Picto.REGLAGES -> { ligne(4f, 6f, 14f, 6f); ligne(18f, 6f, 20f, 6f); rond(16f, 6f, 2f); ligne(4f, 12f, 8f, 12f); ligne(12f, 12f, 20f, 12f); rond(10f, 12f, 2f); ligne(4f, 18f, 16f, 18f); rond(18f, 18f, 2f) }
            Picto.MAIN -> { ligne(7f, 13f, 7f, 6f); ligne(10f, 11f, 10f, 4.5f); ligne(13f, 11f, 13f, 5.5f); ligne(16f, 12f, 16f, 8f); ligne(7f, 13f, 6f, 15f, 9f, 20f, 14f, 21f, 17f, 18f, 16f, 12f) }
            Picto.CROIX_X -> { ligne(6f, 6f, 18f, 18f); ligne(18f, 6f, 6f, 18f) }
            Picto.CROIX -> ligne(9f, 3f, 15f, 3f, 15f, 9f, 21f, 9f, 21f, 15f, 15f, 15f, 15f, 21f, 9f, 21f, 9f, 15f, 3f, 15f, 3f, 9f, 9f, 9f, 9f, 3f)
            Picto.PANSEMENT -> { ligne(5f, 15f, 15f, 5f, 19f, 9f, 9f, 19f, 5f, 15f); point(11f, 11f, 0.9f); point(13f, 13f, 0.9f) }
            Picto.CADENAS -> { ligne(5f, 11f, 19f, 11f, 19f, 21f, 5f, 21f, 5f, 11f); ligne(8f, 11f, 8f, 8f, 10f, 5f, 14f, 5f, 16f, 8f, 16f, 11f) }
            Picto.CLOCHE -> { ligne(6f, 16f, 6f, 9f, 9f, 4.5f, 15f, 4.5f, 18f, 9f, 18f, 16f, 20f, 18f, 4f, 18f, 6f, 16f); ligne(10f, 21f, 14f, 21f) }
            Picto.ATTENTION -> { ligne(12f, 3f, 22f, 20f, 2f, 20f, 12f, 3f); ligne(12f, 10f, 12f, 14f); point(12f, 17f, 1f) }
        }
    }
}

@Composable
fun PastilleCeinture(id: Int, taille: Dp, test: Boolean = false) {
    Box(
        Modifier.size(taille).background(couleurCeinture(id, test), CircleShape)
            .border(max(2f, taille.value / 14f).dp, Blanc.copy(alpha = 0.35f), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Text(if (test || id <= 0) "?" else "$id", color = Blanc, fontWeight = FontWeight.Bold,
            fontSize = (taille.value * 0.42f).sp)
    }
}

@Composable
fun rememberPulsation(): Float {
    val transition = rememberInfiniteTransition(label = "pulsation")
    val echelle by transition.animateFloat(
        initialValue = 1f, targetValue = 1.07f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse), label = "echelle",
    )
    return echelle
}

@Composable
fun rememberOnde(): Float {
    val transition = rememberInfiniteTransition(label = "onde")
    val progression by transition.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "progression",
    )
    return progression
}

private data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

@Composable
fun horloge(): Long {
    var maintenant by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(1000)
            maintenant = System.currentTimeMillis()
        }
    }
    return maintenant
}

fun distanceEtCap(moi: Location?, lat: Double?, lon: Double?): Pair<Float, Float>? {
    if (moi == null || lat == null || lon == null) return null
    val r = FloatArray(2)
    Location.distanceBetween(moi.latitude, moi.longitude, lat, lon, r)
    return Pair(r[0], r[1])
}

fun distanceTexte(maPosition: Location?, lat: Double?, lon: Double?): String? =
    distanceEtCap(maPosition, lat, lon)?.let { metresTexte(it.first) }

fun metresTexte(m: Float): String =
    if (m < 1000f) t("unite_m", m.toInt().coerceAtLeast(0))
    else t("unite_km", String.format(java.util.Locale.FRANCE, "%.1f", m / 1000f))

fun dureeTexte(ms: Long): String {
    val s = (ms / 1000).coerceAtLeast(0)
    return if (s < 3600) "${s / 60}:${(s % 60).toString().padStart(2, '0')}" else "${s / 3600} h ${(s % 3600) / 60} min"
}

fun directionTexte(cap: Float): String {
    val i = (((cap % 360f) + 360f + 22.5f) % 360f / 45f).toInt() % 8
    return t("vers", t("dir_$i"))
}

private fun sonner(context: Context, id: Int) {
    Equipe.faireSonner(id)
    Toast.makeText(context, t("balise_bipe", nomOuvriere(id)), Toast.LENGTH_SHORT).show()
}

fun appeler190(context: Context) {
    ouvrirHorsAppli(context, Intent(Intent.ACTION_DIAL, Uri.parse("tel:190")), t("appel_impossible"))
}

fun ouvrirCarte(context: Context, lat: Double, lon: Double, id: Int) {
    val texte = String.format(java.util.Locale.US, "%.6f,%.6f", lat, lon)
    val intention = Intent(Intent.ACTION_VIEW, Uri.parse("geo:$texte?q=$texte(${Uri.encode(nomOuvriere(id))})"))
    ouvrirHorsAppli(context, intention, t("aucune_carte"))
}

private fun ouvrirHorsAppli(context: Context, intention: Intent, erreur: String) {
    intention.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    val lancer = {
        try {
            context.startActivity(intention)
        } catch (e: Exception) {
            Toast.makeText(context, erreur, Toast.LENGTH_SHORT).show()
        }
    }
    val activite = context as? Activity
    val verrou = context.getSystemService(KeyguardManager::class.java)
    if (activite != null && verrou != null && verrou.isKeyguardLocked) {
        verrou.requestDismissKeyguard(activite, object : KeyguardManager.KeyguardDismissCallback() {
            override fun onDismissSucceeded() {
                lancer()
            }
        })
    } else {
        lancer()
    }
}
