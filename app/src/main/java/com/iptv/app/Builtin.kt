package com.iptv.app

/** Built-in Moroccan channels (public community playlists). Always loaded, merged with the user's links. */
object Builtin {
    const val MA = """#EXTM3U
#EXTINF:-1 group-title="المغرب",Al Aoula الأولى
https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/al_aoula_inter/hls_snrt/index.m3u8
#EXTINF:-1 group-title="المغرب",Al Aoula الأولى
https://streaming.snrtlive.ma/live/slaalaoula/slaalaoula.m3u8
#EXTINF:-1 group-title="المغرب",Al Aoula Laayoune العيون
https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/al_aoula_laayoune/hls_snrt/index.m3u8
#EXTINF:-1 group-title="المغرب",2M المغربية
https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/2m_maroc/hls_snrt/index.m3u8
#EXTINF:-1 group-title="المغرب",2M Monde
https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/2m_monde/hls_video_ts_hy217612tge1f21j83/2m_monde.m3u8
#EXTINF:-1 group-title="المغرب",Arryadia الرياضية
https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/arriadia/hls_snrt/index.m3u8
#EXTINF:-1 group-title="المغرب",Athaqafia الثقافية
https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/arrabiaa/hls_snrt/index.m3u8
#EXTINF:-1 group-title="المغرب",Al Maghribia المغربية
http://cdnamd-hls-globecast.akamaized.net/live/ramdisk/al_maghribia_snrt/hls_snrt/index.m3u8
#EXTINF:-1 group-title="المغرب",Assadissa السادسة
https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/assadissa/hls_snrt/index.m3u8
#EXTINF:-1 group-title="المغرب",Tamazight TV الأمازيغية
https://cdnamd-hls-globecast.akamaized.net/live/ramdisk/tamazight_tv8_snrt/hls_snrt/index.m3u8
#EXTINF:-1 group-title="المغرب",Tamazight TV الأمازيغية
http://cdn-hls.globecast.tv/live/ramdisk/tamazight_tv8_snrt/hls_snrt/index.m3u8
#EXTINF:-1 group-title="المغرب",Medi1 TV ميدي 1
https://streaming1.medi1tv.com/live/smil:medi1tv.smil/playlist.m3u8
#EXTINF:-1 group-title="المغرب",Medi1 TV ميدي 1
http://streaming.medi1tv.com/live/Medi1tvmaghreb.sdp/chunklist.m3u8
#EXTINF:-1 group-title="المغرب",Medi1 TV Arabic ميدي 1 عربية
https://streaming1.medi1tv.com/live/smil:medi1ar.smil/playlist.m3u8
#EXTINF:-1 group-title="المغرب",M24 إم 24
https://www.m24tv.ma/live/smil:OutStream1.smil/playlist.m3u8
#EXTINF:-1 group-title="راديو المغرب",Radio Idaa Watanya الإذاعة الوطنية
http://cdnamd-hls-globecast.akamaized.net/live/ramdisk/radio_idaa_watanya/hls_snrt_radio/index.m3u8
#EXTINF:-1 group-title="راديو المغرب",Radio Amazigh الإذاعة الأمازيغية
http://cdnamd-hls-globecast.akamaized.net/live/ramdisk/radio_amazigh/hls_snrt_radio/index.m3u8
"""

    const val MBC = """#EXTM3U
#EXTINF:-1 group-title="MBC",MBC 1 إم بي سي 1
https://d3o3cim6uzorb4.cloudfront.net/out/v1/0965e4d7deae49179172426cbfb3bc5e/index.m3u8
#EXTINF:-1 group-title="MBC",MBC 1 إم بي سي 1
https://shls-live-ak.akamaized.net/out/v1/0965e4d7deae49179172426cbfb3bc5e/index.m3u8
#EXTINF:-1 group-title="MBC",MBC 1 إم بي سي 1
https://shls-mbc1na-prod-dub.shahid.net/out/v1/84ab37e99d6e4b16b33c6600f94f6ccb/index.m3u8
#EXTINF:-1 group-title="MBC",MBC 1 إم بي سي 1
https://mbc-1-usa-ak.akamaized.net/out/v1/8c1ce74bfd0743aab1026ef5b2aecfa4/index.m3u8
#EXTINF:-1 group-title="MBC",MBC 3 إم بي سي 3
https://shls-mbc3-prod-dub.shahid.net/out/v1/d5bbe570e1514d3d9a142657d33d85e6/index.m3u8
#EXTINF:-1 group-title="MBC",MBC 3 إم بي سي 3
https://mbc-3-usa-ak.akamaized.net/out/v1/8bbfec9446d84c9ea0dfa34edede6db9/index.m3u8
#EXTINF:-1 group-title="MBC",MBC 4 إم بي سي 4
https://mbc4-prod-dub-ak.akamaized.net/out/v1/c08681f81775496ab4afa2bac7ae7638/index.m3u8
#EXTINF:-1 group-title="MBC",MBC 4 إم بي سي 4
https://shls-mbc4-prod-dub.shahid.net/out/v1/c08681f81775496ab4afa2bac7ae7638/index.m3u8
#EXTINF:-1 group-title="MBC",MBC 5 إم بي سي 5
https://shls-mbc5-prod-dub.shahid.net/out/v1/2720564b6a4641658fdfb6884b160da2/index.m3u8
#EXTINF:-1 group-title="MBC",MBC Drama إم بي سي دراما
https://mbcdrama-usa-ak.akamaized.net/out/v1/876f960feec24a8aba9e9d3f9023174b/index.m3u8
#EXTINF:-1 group-title="MBC",MBC Drama إم بي سي دراما
https://shls-mbcdramaksa-prod-dub.shahid.net/out/v1/ce0f0762d89e4394a856c5fd13e43645/index.m3u8
#EXTINF:-1 group-title="MBC",MBC Bollywood إم بي سي بوليود
https://shls-mbcbollywood-prod-dub.shahid.net/out/v1/a79c9d7ef2a64a54a64d5c4567b3462a/index.m3u8
#EXTINF:-1 group-title="MBC",MBC Masr إم بي سي مصر
https://shls-masr-ak.akamaized.net/out/v1/d5036cabf11e45bf9d0db410ca135c18/index.m3u8
"""
}
