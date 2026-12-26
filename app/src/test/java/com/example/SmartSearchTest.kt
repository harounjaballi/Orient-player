package com.example

import com.example.core.SmartSearch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SmartSearchTest {
    private val channels = listOf(
        "FR - TF1 FHD", "FR - France 2 HD", "FR - France 24", "AR: beIN SPORTS 1 HD", "AR: beIN SPORTS 2 HD", "AR: beIN SPORTS 12",
        "FR - CANAL+ SPORT ᴴᴰ", "FR - Canal+ Cinéma", "الجزيرة الإخبارية", "TN - Watania 1", "TN - El Hiwar Ettounsi", "US - Action Max"
    )

    private fun search(query: String, items: List<String> = channels, details: (String) -> List<String> = { emptyList() }) =
        SmartSearch(query).find(items, { it }, details)

    @Test
    fun ignoreAccentsMajusculesEtPonctuation() {
        assertEquals(listOf("FR - Canal+ Cinéma"), search("CINEMA"))
        assertEquals(listOf("FR - CANAL+ SPORT ᴴᴰ"), search("canal plus sport hd"))
        assertEquals(listOf("FR - CANAL+ SPORT ᴴᴰ", "FR - Canal+ Cinéma"), search("canal+"))
        assertEquals(listOf("الجزيرة الإخبارية"), search("الجزيره الاخباريه"))
        assertEquals(listOf("الجزيرة الإخبارية"), search("جزيرة"))
    }

    @Test
    fun acceptelesMotsDansToutOrdreEtLesEspacesOublies() {
        assertEquals("AR: beIN SPORTS 2 HD", search("sport 2 bein").first())
        assertEquals("AR: beIN SPORTS 1 HD", search("bein sport1").first())
        assertEquals(3, search("beinsport").size)
        assertEquals("FR - France 2 HD", search("france2").first())
    }

    @Test
    fun leMeilleurResultatEstEnPremier() {
        val films = listOf("Le retour de Batman", "Batman Begins", "Batman", "Lego Batman", "Batmania")
        assertEquals(listOf("Batman", "Batman Begins", "Batmania", "Le retour de Batman", "Lego Batman"), search("batman", films))
        assertEquals("« 2 » ne cherche pas « 12 »", listOf("FR - France 2 HD", "AR: beIN SPORTS 2 HD", "FR - France 24"), search("2"))
    }

    @Test
    fun corrigeUneFauteSeulementSansAutreResultat() {
        assertEquals(listOf("TN - Watania 1"), search("wattania"))
        assertEquals(listOf("TN - El Hiwar Ettounsi"), search("hiwra tounsi".replace("tounsi", "ettounsi")))
        assertEquals(listOf("FR - France 2 HD", "FR - France 24"), search("frnace 2"))
        assertEquals(emptyList<String>(), search("xyzabc"))
        assertEquals(emptyList<String>(), search("tf9"))
    }

    @Test
    fun chercheAussiDansLesDetailsEtParNumero() {
        val films = listOf("Inception", "Leonardo le chat")
        val cast = { film: String -> if (film == "Inception") listOf("Science-Fiction", "Leonardo DiCaprio", "2010") else emptyList() }
        assertEquals(listOf("Leonardo le chat", "Inception"), search("leonardo", films, cast))
        assertEquals(listOf("Inception"), search("inception 2010", films, cast))
        assertEquals(listOf("FR - France 24"), SmartSearch("102").find(channels, { it }, { emptyList() }, { 100 + channels.indexOf(it) }))
    }

    @Test
    fun resteRapideAvec50000Films() {
        val films = List(50_000) { "Le très grand film numéro $it (${1990 + it % 30}) VF" }
        search("film", films.take(2_000))
        val start = System.currentTimeMillis()
        assertEquals("Le très grand film numéro 41234 (2004) VF", search("numero 41234", films).single())
        search("introuvable", films)
        val duration = System.currentTimeMillis() - start
        println("Deux recherches dans 50 000 films : $duration ms")
        assertTrue("$duration ms", duration < 3_000)
    }
}
