// Text protocol shared with the relay and belts: "ID=3;TYPE=CHUTE;N=12;LAT=..;LON=..".
package tn.sanad.cheffe

object Protocole {

    fun lire(ligne: String): Map<String, String> {
        val champs = mutableMapOf<String, String>()
        for (morceau in ligne.trim().split(';')) {
            val texte = morceau.trim()
            if (texte.isEmpty()) continue
            val egal = texte.indexOf('=')
            if (egal > 0) {
                champs[texte.substring(0, egal).trim().uppercase()] = texte.substring(egal + 1).trim()
            } else {
                champs[texte.uppercase()] = ""
            }
        }
        return champs
    }

    fun recu(id: Int, n: Int) = "ID=$id;CMD=RECU;N=$n"
    fun vu(id: Int, n: Int) = "ID=$id;CMD=VU;N=$n"
    fun fermer(id: Int, n: Int) = "ID=$id;CMD=FERME;N=$n"
    fun bip(id: Int) = "ID=$id;CMD=BIP"
}
