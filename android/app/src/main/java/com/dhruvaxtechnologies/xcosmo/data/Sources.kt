package com.dhruvaxtechnologies.xcosmo.data

/** Where a piece of information came from — shown as a tappable source chip in the app. */
data class Source(val name: String, val url: String, val note: String = "")

object Sources {
    val celestrakGp = Source("CelesTrak GP data (US Space Force 18 SDS orbits)", "https://celestrak.org/NORAD/elements/",
        "Mean orbital elements published by the US Space Force, redistributed by CelesTrak; refreshed every 2 h.")
    val celestrakSatcat = Source("CelesTrak SATCAT", "https://celestrak.org/satcat/")
    val socrates = Source("CelesTrak SOCRATES Plus", "https://celestrak.org/SOCRATES/",
        "Conjunction screening of active satellites against the full public catalogue, 3 runs a day, 5 km threshold.")
    val spaceTrack = Source("Space-Track.org (your account)", "https://www.space-track.org/")
    val sgp4 = Source("SGP4 model — Vallado et al., 'Revisiting Spacetrack Report #3' (2006)", "https://celestrak.org/publications/AIAA/2006-6753/",
        "Positions and passes are calculated on this phone with the standard SGP4 orbit model.")
    val launchLibrary = Source("The Space Devs — Launch Library 2", "https://thespacedevs.com/llapi")
    val jplCad = Source("NASA/JPL CNEOS — close approach data", "https://cneos.jpl.nasa.gov/ca/")
    val jplSentry = Source("NASA/JPL CNEOS — Sentry impact monitoring", "https://cneos.jpl.nasa.gov/sentry/")
    val jplFireball = Source("NASA/JPL CNEOS — fireball reports", "https://cneos.jpl.nasa.gov/fireballs/")
    val jplSbdb = Source("NASA/JPL Small-Body Database", "https://ssd.jpl.nasa.gov/tools/sbdb_query.html")
    val swpc = Source("NOAA Space Weather Prediction Center", "https://www.swpc.noaa.gov/")
    val imo = Source("International Meteor Organization — meteor shower calendar", "https://www.imo.net/resources/calendar/")
    val nasaEclipse = Source("NASA Eclipse Web Site (F. Espenak)", "https://eclipse.gsfc.nasa.gov/eclipse.html")
    val openMeteo = Source("Open-Meteo geocoding (GeoNames)", "https://open-meteo.com/en/docs/geocoding-api")
    val naturalEarth = Source("Natural Earth (via world-atlas)", "https://www.naturalearthdata.com/")
    val gemini = Source("Explainer written by Google Gemini from the data above", "https://ai.google.dev/",
        "AI-written summary; check the source links for exact figures.")

    val all = listOf(celestrakGp, celestrakSatcat, socrates, sgp4, launchLibrary, jplCad, jplSentry, jplFireball,
        jplSbdb, swpc, imo, nasaEclipse, openMeteo, naturalEarth, spaceTrack, gemini)
}
