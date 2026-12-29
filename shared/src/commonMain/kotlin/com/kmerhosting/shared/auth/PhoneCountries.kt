package com.kmerhosting.shared.auth

/** A country of the sign-up form: ISO code in lowercase ("cm") and calling code ("237"), empty when it has none. */
data class PhoneCountry(val code: String, val calling: String)

object PhoneCountries {
    /** The 249 countries and territories of ISO 3166-1, by code. */
    val all: List<PhoneCountry> = (
        "ad376 ae971 af93 ag1 ai1 al355 am374 ao244 aq ar54 as1 at43 au61 aw297 ax358 az994 ba387 bb1 bd880 be32 bf226 bg359 bh973 bi257 bj229 bl590 " +
        "bm1 bn673 bo591 bq599 br55 bs1 bt975 bv bw267 by375 bz501 ca1 cc61 cd243 cf236 cg242 ch41 ci225 ck682 cl56 cm237 cn86 co57 cr506 cu53 cv238 " +
        "cw599 cx61 cy357 cz420 de49 dj253 dk45 dm1 do1 dz213 ec593 ee372 eg20 eh212 er291 es34 et251 fi358 fj679 fk500 fm691 fo298 fr33 ga241 gb44 " +
        "gd1 ge995 gf594 gg44 gh233 gi350 gl299 gm220 gn224 gp590 gq240 gr30 gs gt502 gu1 gw245 gy592 hk852 hm hn504 hr385 ht509 hu36 id62 ie353 " +
        "il972 im44 in91 io246 iq964 ir98 is354 it39 je44 jm1 jo962 jp81 ke254 kg996 kh855 ki686 km269 kn1 kp850 kr82 kw965 ky1 kz7 la856 lb961 lc1 " +
        "li423 lk94 lr231 ls266 lt370 lu352 lv371 ly218 ma212 mc377 md373 me382 mf590 mg261 mh692 mk389 ml223 mm95 mn976 mo853 mp1 mq596 mr222 ms1 " +
        "mt356 mu230 mv960 mw265 mx52 my60 mz258 na264 nc687 ne227 nf672 ng234 ni505 nl31 no47 np977 nr674 nu683 nz64 om968 pa507 pe51 pf689 pg675 " +
        "ph63 pk92 pl48 pm508 pn pr1 ps970 pt351 pw680 py595 qa974 re262 ro40 rs381 ru7 rw250 sa966 sb677 sc248 sd249 se46 sg65 sh290 si386 sj47 " +
        "sk421 sl232 sm378 sn221 so252 sr597 ss211 st239 sv503 sx1 sy963 sz268 tc1 td235 tf tg228 th66 tj992 tk690 tl670 tm993 tn216 to676 tr90 tt1 " +
        "tv688 tw886 tz255 ua380 ug256 um us1 uy598 uz998 va39 vc1 ve58 vg1 vi1 vn84 vu678 wf681 ws685 ye967 yt262 za27 zm260 zw263 "
        ).trim().split(' ').map { PhoneCountry(it.take(2), it.drop(2)) }

    private val known = all.map { it.calling }.filter { it.isNotEmpty() }.toSet()

    fun of(code: String): PhoneCountry? = all.firstOrNull { it.code == code.lowercase() }

    /** Digits only: "+237", "00237" and "237" all give "237". */
    fun digits(calling: String): String = calling.filter { it in '0'..'9' }.trimStart('0')

    fun isKnown(calling: String): Boolean = digits(calling) in known

    /** True when nothing contradicts the country: an empty code, or a country without one, is accepted. */
    fun matches(calling: String, country: String): Boolean {
        val expected = of(country)?.calling.orEmpty()
        return digits(calling).isEmpty() || expected.isEmpty() || digits(calling) == expected
    }

    private const val ACCENTS = "àáâãäåāăąçćčďđèéêëēėęěğìíîïīįıłñńňòóôõöøōőřśşšșťțùúûüūůűýÿźżž"
    private const val PLAIN = "aaaaaaaaacccddeeeeeeeegiiiiiiilnnnoooooooorssssttuuuuuuuyyzzz"

    /** Name reduced to its plain letters, to sort and search: "Côte d’Ivoire" and "cote d ivoire" are the same. */
    fun plain(name: String): String = buildString {
        name.lowercase().forEach { letter ->
            val at = ACCENTS.indexOf(letter)
            if (at >= 0) append(PLAIN[at]) else if (letter.isLetterOrDigit() || letter.category.isMark) append(letter)
        }
    }

    private val CharCategory.isMark get() = this == CharCategory.NON_SPACING_MARK || this == CharCategory.COMBINING_SPACING_MARK
}
