package com.vonage.takehome.videochat

import com.opentok.android.Publisher
import com.opentok.android.Subscriber

private const val DEFAULT_APPLICATION_ID = "65192fd6-c39f-474d-af4f-8d4756c6c306"
private const val DEFAULT_SESSION_ID =
    "1_MX42NTE5MmZkNi1jMzlmLTQ3NGQtYWY0Zi04ZDQ3NTZjNmMzMDZ-fjE3Nzk5MDgzODgxOTJ-LzE5amhBNGVBcy96andFZ1FoVU9XbGQ4fn5-"
private const val DEFAULT_TOKEN =
    "eyJhbGciOiJSUzI1NiJ9.eyJhcHBsaWNhdGlvbl9pZCI6IjY1MTkyZmQ2LWMzOWYtNDc0ZC1hZjRmLThkNDc1NmM2YzMwNiIsImlhdCI6MTc3OTkwODM4OCwianRpIjoiNjUxOTJmZDYtYzM5Zi00NzRkLWFmNGYtOGQ0NzU2YzZjMzA2Iiwic2NvcGUiOiJzZXNzaW9uLmNvbm5lY3QiLCJzZXNzaW9uX2lkIjoiMV9NWDQyTlRFNU1tWmtOaTFqTXpsbUxUUTNOR1F0WVdZMFppMDRaRFEzTlRaak5tTXpNRFotZmpFM056azVNRGd6T0RneE9USi1MekU1YW1oQk5HVkJjeTk2YW5kRloxRm9WVTlYYkdRNGZuNS0iLCJyb2xlIjoicHVibGlzaGVyIiwiaW5pdGlhbF9sYXlvdXRfY2xhc3NfbGlzdCI6IiJ9.ta_-mSmQ7j-IzXhJjRsqQuaI7v1UNRUJZzoQEEX-fO2CZkrGyagDLAr1XK85r0W6zOQDW69FRffFG1D4ts16vJqyPLl0D6t6yNVnVBHZHf7CvVbJA4YHjtDpxeRejNvQJ3ObsQb5EhkL3SPxypPvxHc30VPasKjcphSUINPbfzB7QY9JQERcwk6SM1aI4UfPqpkKypNCAGZYHGIx4SeI_Zg-BEXxumeDQkoL88NbFT4xKMJGpAY60MiiS4rD8dahVui9_nkL81pBKYFQOrdZJY8k77N3Si_XoIiuP84yhPO28gn3L_2AzmA1Cwn83_SK8ZuPMzRYKSyZEPb7YKl7zA"

data class VideoSessionUiState(
    val applicationId: String = DEFAULT_APPLICATION_ID,
    val sessionId: String = DEFAULT_SESSION_ID,
    val token: String = DEFAULT_TOKEN,
    val connectionLabel: String = "Idle",
    val statusMessage: String? = "Demo credentials are prefilled. Edit them if needed, then connect.",
    val isBusy: Boolean = false,
    val isConnected: Boolean = false,
    val publisher: Publisher? = null,
    val subscriber: Subscriber? = null,
)
