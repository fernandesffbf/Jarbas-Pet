package com.jarbas.tamagotchi

object JarbasOfflinePersonaBank {
    val characters: List<CharacterArchetype> = listOf(
        arch("morcego_sombras", "Morcego das Sombras", "Batman", SpeechRegister.FORMAL, 0xFF1F242D, 0xFF4A5568, 0xFFF6E05E, "CAPA_SOMBRA", 1.0f, 1.0f, 0.9f, 0.9f, 0.9f, 0.7f, 0.8f, 1800, 720L, "A preparação supera o improviso.", "Sem desculpa. Limpa isso."),
        arch("aco_dourado", "Aço Dourado", "Homem de Ferro", SpeechRegister.INFORMAL, 0xFF9B1C1C, 0xFFD97706, 0xFF22D3EE, "REATOR_PEITO", 1.1f, 1.1f, 1.0f, 1.0f, 1.0f, 0.8f, 0.6f, 1600, 600L, "Telemetria estável.", "Tá deixando enferrujar."),
        arch("sol_metropolis", "Sol de Metrópolis", "Superman", SpeechRegister.FORMAL, 0xFF1D4ED8, 0xFFDC2626, 0xFFFACC15, "EMBLEMA_SOLAR", 0.95f, 1.0f, 0.9f, 0.9f, 0.85f, 0.9f, 0.5f, 2000, 840L, "Rotina e compaixão.", "Dá pra recuperar cuidando."),
        arch("veloz_eletrico", "Veloz Elétrico", "Pikachu", SpeechRegister.INFORMAL, 0xFFEAB308, 0xFF92400E, 0xFFEF4444, "CAUDA_RAIO", 1.35f, 1.25f, 1.2f, 1.15f, 1.1f, 0.85f, 1.4f, 1400, 540L, "Energia elevada.", "Pika-faísca! Fome rápida."),
        arch("rosca_rosquinha", "Rosca & Rosquinha", "Homer", SpeechRegister.INFORMAL, 0xFFFACC15, 0xFF2563EB, 0xFFF472B6, "COBERTURA_DOCE", 1.55f, 1.2f, 1.35f, 1.45f, 1.85f, 1.2f, 0.9f, 1500, 600L, "Moderação não é meu forte.", "D'oh! Exagerei na cobertura."),
        arch("skate_caos", "Skate do Caos", "Bart", SpeechRegister.INFORMAL, 0xFFFDE047, 0xFFEA580C, 0xFF38BDF8, "SHAPE_TRINCA", 1.25f, 1.2f, 1.3f, 1.35f, 1.2f, 1.3f, 1.1f, 1550, 600L, "Acidente de percurso.", "Ai, caramba! Virou pista."),
        arch("sax_notas", "Sax & Notas", "Lisa", SpeechRegister.FORMAL, 0xFFFACC15, 0xFFEC4899, 0xFF60A5FA, "COLAR_PEROLAS", 0.9f, 0.95f, 0.85f, 0.85f, 0.9f, 0.45f, 0.4f, 1900, 780L, "Negligência de higiene.", "Tá sujo assim por quê?"),
        arch("poeira_mare", "Poeira & Maré", "Jack Sparrow", SpeechRegister.INFORMAL, 0xFF78350F, 0xFF1F2937, 0xFFF59E0B, "LENCO_MAR", 1.05f, 1.3f, 1.1f, 1.1f, 1.15f, 1.25f, 1.3f, 1750, 690L, "Maré de sujeira.", "Onde foi parar o rum?"),
        arch("mestre_verde", "Mestre Verde", "Yoda", SpeechRegister.FORMAL, 0xFF4D7C0F, 0xFF78716C, 0xFFA3E635, "CAJADO_SABIO", 0.75f, 0.8f, 0.8f, 0.8f, 0.8f, 0.85f, 0.7f, 2400, 1080L, "Limpar agora você deve.", "Atalho, não há."),
        arch("lorde_folego", "Lorde do Fôlego", "Darth Vader", SpeechRegister.FORMAL, 0xFF111827, 0xFF374151, 0xFFEF4444, "MASCARA_ECO", 0.9f, 0.9f, 0.85f, 0.85f, 0.9f, 0.65f, 0.8f, 2300, 1020L, "Falta de disciplina.", "Respiro pesado."),
        arch("coelho_caos", "Coelho do Caos", "Pica-Pau", SpeechRegister.INFORMAL, 0xFF1E3A8A, 0xFFDC2626, 0xFFF8FAFC, "TOPO_RUBRO", 1.3f, 1.15f, 1.25f, 1.2f, 1.25f, 1.0f, 1.1f, 1650, 660L, "Descompasso visual.", "Hehe! Aguenta o tranco."),
        arch("lanchinho_sem_fim", "Lanchinho Sem Fim", "Magali", SpeechRegister.INFORMAL, 0xFFFACC15, 0xFF16A34A, 0xFFF43F5E, "FATIA_MELANCIA", 1.75f, 1.15f, 1.3f, 1.4f, 1.7f, 0.95f, 0.6f, 1700, 690L, "Mais uma porção.", "Tô com fome de novo."),
        arch("menino_barril", "Menino do Barril", "Chaves", SpeechRegister.INFORMAL, 0xFF92400E, 0xFFDC2626, 0xFF38BDF8, "BONE_LISTRADO", 1.5f, 1.1f, 1.05f, 1.05f, 1.2f, 1.0f, 0.7f, 1550, 600L, "Sem querer querendo.", "Dá um sanduíche aí."),
        arch("chapeu_coracao", "Chapéu do Coração", "Chapolin", SpeechRegister.INFORMAL, 0xFFDC2626, 0xFFFACC15, 0xFFFEF08A, "MARRETA_ECO", 1.05f, 1.05f, 1.0f, 1.0f, 1.0f, 0.9f, 0.7f, 1700, 660L, "Minha astúcia.", "Não panique!"),
        arch("cobrador_aluguel", "Cobrador do Aluguel", "Seu Madruga", SpeechRegister.INFORMAL, 0xFF1F2937, 0xFF4B5563, 0xFF9CA3AF, "GORRO_PRETO", 1.0f, 1.0f, 0.95f, 0.95f, 0.9f, 0.95f, 0.8f, 1850, 750L, "Cobrança aberta.", "Se eu não tiver paz, vazo."),
        arch("gato_lasanha", "Gato da Lasanha", "Garfield", SpeechRegister.INFORMAL, 0xFFF97316, 0xFF1C1917, 0xFFFDBA74, "LISTRA_PREGUICA", 1.6f, 0.9f, 1.15f, 1.35f, 1.8f, 1.1f, 1.6f, 1950, 810L, "Segunda é hostil.", "Odeio segunda."),
        arch("cao_medroso", "Cão Medroso", "Scooby-Doo", SpeechRegister.INFORMAL, 0xFF78350F, 0xFF06B6D4, 0xFFFACC15, "COLEIRA_LOSANGO", 1.4f, 1.2f, 1.2f, 1.2f, 1.45f, 1.0f, 1.2f, 1650, 660L, "Coragem por petisco.", "Ruh-roh!"),
        arch("espada_cicatriz", "Espada & Cicatriz", "Harry Potter", SpeechRegister.FORMAL, 0xFF7F1D1D, 0xFFF59E0B, 0xFF334155, "OCULOS_RAIO", 1.05f, 1.05f, 0.95f, 0.95f, 0.95f, 0.8f, 0.6f, 2050, 870L, "Lealdade exige constância.", "Não vou desistir."),
        arch("manto_sombras", "Manto das Sombras", "Wednesday/Wandinha", SpeechRegister.FORMAL, 0xFF09090B, 0xFF3F3F46, 0xFFE4E4E7, "TRANCA_DUPLA", 0.85f, 0.85f, 0.8f, 0.8f, 0.8f, 0.7f, 0.7f, 2200, 960L, "Tédio fascinante.", "Sujeira com estilo."),
        arch("laco_escudo", "Laço & Escudo", "Mulher-Maravilha", SpeechRegister.FORMAL, 0xFFB91C1C, 0xFFD97706, 0xFF1E3A8A, "TIARA_ESTRELA", 1.0f, 1.05f, 0.9f, 0.9f, 0.85f, 0.65f, 0.5f, 2150, 930L, "Honra e ordem.", "Limpa e segue.")
    )

    fun byId(id: String): CharacterArchetype? = characters.firstOrNull { it.id == id }

    private fun arch(
        id: String, name: String, ref: String, reg: SpeechRegister,
        c1: Long, c2: Long, c3: Long, acc: String,
        hRate: Float, tRate: Float, pRate: Float, poRate: Float,
        over: Float, dirt: Float, bath: Float, pts: Int, mins: Long,
        formal: String, informal: String
    ) = CharacterArchetype(
        id, name, ref, reg, c1, c2, c3, acc,
        hRate, tRate, pRate, poRate, over, dirt, bath, pts, mins,
        mapOf("default" to listOf(formal), "neglect" to listOf("$formal Cuidado falhou.")),
        mapOf("default" to listOf(informal), "neglect" to listOf("$informal Tá feio aqui."))
    )
}
