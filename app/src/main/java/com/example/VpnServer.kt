package com.example

data class VpnServer(
    val hostName: String,
    val ip: String,
    val score: Long,
    val ping: Int,
    val speed: Long,
    val countryLong: String,
    val countryShort: String,
    val numVpnConnections: Long,
    val operatorName: String,
    val message: String,
    val openVpnConfigDataBase64: String
) {
    val flagEmoji: String
        get() {
            if (countryShort.length != 2) return "🌐"
            return try {
                val firstChar = Character.codePointAt(countryShort.uppercase(), 0) - 0x41 + 0x1F1E6
                val secondChar = Character.codePointAt(countryShort.uppercase(), 1) - 0x41 + 0x1F1E6
                String(Character.toChars(firstChar)) + String(Character.toChars(secondChar))
            } catch (e: Exception) {
                "🌐"
            }
        }

    val speedMbps: Double
        get() = speed.toDouble() / 1_000_000.0

    val displayHostName: String
        get() {
            val dotIndex = hostName.indexOf('.')
            return if (dotIndex > 0) {
                val subdomain = hostName.substring(0, dotIndex)
                val domain = hostName.substring(dotIndex)
                val maskedSubdomain = subdomain.map { if (it.isDigit()) '*' else it }.joinToString("")
                maskedSubdomain + domain
            } else {
                hostName
            }
        }

    val displayName: String
        get() {
            val dotIndex = hostName.indexOf('.')
            val subdomain = if (dotIndex > 0) hostName.substring(0, dotIndex) else hostName
            // Extract digits from the subdomain
            val digits = subdomain.filter { it.isDigit() }
            val serverNum = if (digits.isNotEmpty()) {
                if (digits.length > 4) {
                    "#" + digits.takeLast(3)
                } else {
                    "#$digits"
                }
            } else {
                // fallback to last part of IP
                "#" + (ip.split(".").lastOrNull() ?: "")
            }
            
            val formattedOperator = operatorName.trim().let { op ->
                when {
                    op.lowercase() == "anonymous" -> ""
                    op.lowercase() == "unknown" -> ""
                    // If operator name is basically a long string of numbers or same as hostName/ip, hide it
                    op.all { it.isDigit() } -> ""
                    op.lowercase().contains("opengw") -> ""
                    op.lowercase().contains("vpn") && op.any { it.isDigit() } -> ""
                    else -> op.replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
                }
            }
            
            return buildString {
                append(countryLong)
                if (serverNum.isNotEmpty() && serverNum != "#") {
                    append(" ")
                    append(serverNum)
                }
                if (formattedOperator.isNotEmpty()) {
                    append(" - ")
                    append(formattedOperator)
                }
            }
        }

    val region: String
        get() {
            return when (countryShort.uppercase()) {
                "JP", "KR", "TW", "VN", "TH", "HK", "CN", "IN", "SG", "ID", "PH", "MY", "KH", "MM", "LA", "PK", "BD", "LK", "NP", "KZ", "UZ", "AM", "GE", "AZ" -> "Asia"
                "US", "CA", "MX", "CR", "PA", "GT", "HN", "NI", "SV" -> "North America"
                "GB", "UK", "DE", "FR", "NL", "UA", "PL", "SE", "NO", "FI", "DK", "CH", "IT", "ES", "RU", "RO", "HU", "CZ", "SK", "BG", "GR", "AT", "BE", "PT", "IE", "TR" -> "Europe"
                "BR", "AR", "CL", "CO", "PE", "VE", "EC", "BO", "PY", "UY" -> "South America"
                "AU", "NZ", "FJ", "PG" -> "Oceania"
                "ZA", "EG", "NG", "KE", "MA", "DZ", "TN" -> "Africa"
                else -> {
                    val lower = countryLong.lowercase()
                    when {
                        lower.contains("japan") || lower.contains("korea") || lower.contains("taiwan") || lower.contains("viet") || lower.contains("thai") || lower.contains("china") || lower.contains("singapore") || lower.contains("india") || lower.contains("hong kong") -> "Asia"
                        lower.contains("united states") || lower.contains("canada") || lower.contains("mexico") || lower.contains("america") -> "North America"
                        lower.contains("united kingdom") || lower.contains("germany") || lower.contains("france") || lower.contains("netherlands") || lower.contains("russia") || lower.contains("europe") -> "Europe"
                        lower.contains("brazil") || lower.contains("argentina") || lower.contains("chile") -> "South America"
                        lower.contains("australia") || lower.contains("zealand") -> "Oceania"
                        lower.contains("africa") || lower.contains("egypt") -> "Africa"
                        else -> "Others"
                    }
                }
            }
        }
}
