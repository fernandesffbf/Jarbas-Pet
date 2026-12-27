    private fun startWakeLoop() {
        val hasMicPerm = ContextCompat.checkSelfPermission(
            this,
            android.Manifest.permission.RECORD_AUDIO
        ) == android.content.pm.PackageManager.PERMISSION_GRANTED
        if (!hasMicPerm) {
            updateMood(mood, "Sem permissao de mic")
            return
        }
        if (!running || !screenOn || speakingNow) return
        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            updateMood(mood, "Voz indisponivel no aparelho")
            return
        }

        recognizer?.destroy()
        recognizer = SpeechRecognizer.createSpeechRecognizer(this).apply {
            setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    updateMood(mood, "Ouvindo...")
                }
                override fun onBeginningOfSpeech() {
                    updateMood(mood, "Captando voz...")
                }
                override fun onResults(results: Bundle?) {
                    val text = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()?.trim().orEmpty()
                    if (text.isNotBlank()) {
                        lastInteractionMs = System.currentTimeMillis()
                        val lower = text.lowercase(Locale("pt", "BR"))
                        memory.learnFromUserSpeech(text)
                        memory.appendEvent("USUARIO", text)
                        val matchedApp = apps.keys.firstOrNull { lower.contains(it) }
                        when {
                            lower.contains("abrir ") && matchedApp != null -> { openAppByName(matchedApp); speak("Abrindo $matchedApp.") }
                            lower.contains("comer") || lower.contains("comida") -> { memory.feed(); speak("Valeu pela comida!") }
                            lower.contains("agua") || lower.contains("água") -> { memory.hydrate(); speak("Agua na area!") }
                            lower.contains("remedio") || lower.contains("remédio") -> speak(memory.useMedicine())
                            lower.contains("status") -> speak(memory.statusSummary())
                            lower.startsWith("corrige ") -> { memory.registerCorrection("anterior", text); speak("Corrigido e aprendido.") }
                            lower.startsWith("ensina ") || lower.startsWith("estudar ") -> { memory.registerStudySession(text); reactWithBrain("ESTUDO: $text", +2, "NONE", false) }
                            else -> reactWithBrain("Usuario disse: \"$text\"", +1, "NONE", false)
                        }
                    }
                    scheduleRestart(900)
                }
                override fun onError(error: Int) {
                    val reason = when (error) {
                        SpeechRecognizer.ERROR_AUDIO -> "Erro mic (audio)"
                        SpeechRecognizer.ERROR_CLIENT -> "Erro mic (cliente)"
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> "Sem perm. mic"
                        SpeechRecognizer.ERROR_NETWORK -> "Sem rede p/ voz"
                        SpeechRecognizer.ERROR_NETWORK_TIMEOUT -> "Timeout voz"
                        SpeechRecognizer.ERROR_NO_MATCH -> "Nao entendi"
                        SpeechRecognizer.ERROR_RECOGNIZER_BUSY -> "Mic ocupado"
                        SpeechRecognizer.ERROR_SERVER -> "Erro servidor voz"
                        else -> "Erro voz #$error"
                    }
                    updateMood(mood, reason)
                    scheduleRestart(1800)
                }
                override fun onRmsChanged(rmsdB: Float) {}
                override fun onBufferReceived(buffer: ByteArray?) {}
                override fun onEndOfSpeech() {}
                override fun onPartialResults(partialResults: Bundle?) {}
                override fun onEvent(eventType: Int, params: Bundle?) {}
            })
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, "pt-BR")
            }
            try {
                startListening(intent)
            } catch (e: Exception) {
                updateMood(mood, "Falha mic: ${e.javaClass.simpleName}")
                scheduleRestart(1800)
            }
        }
    }
