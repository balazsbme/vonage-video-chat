package com.vonage.takehome.videochat

import com.opentok.android.Publisher
import com.opentok.android.Subscriber

private const val DEFAULT_APPLICATION_ID = "83e598aa-d225-48be-8296-e131a64839ca"
private const val DEFAULT_SESSION_ID =
    "2_MX44M2U1OThhYS1kMjI1LTQ4YmUtODI5Ni1lMTMxYTY0ODM5Y2F-fjE3Nzk5MTY3NDEzNDV-VU1BTkxDdGRiR3d1dVFML2FnbG5sa1hLfn5-"
private const val DEFAULT_TOKEN =
    "eyJhbGciOiJSUzI1NiIsInR5cCI6IkpXVCJ9.eyJzY29wZSI6InNlc3Npb24uY29ubmVjdCIsInNlc3Npb25faWQiOiIyX01YNDRNMlUxT1RoaFlTMWtNakkxTFRRNFltVXRPREk1TmkxbE1UTXhZVFkwT0RNNVkyRi1makUzTnprNU1UWTNOREV6TkRWLVZVMUJUa3hEZEdSaVIzZDFkVkZNTDJGbmJHNXNhMWhMZm41LSIsInJvbGUiOiJwdWJsaXNoZXIiLCJpbml0aWFsX2xheW91dF9jbGFzc19saXN0IjoiIiwiZXhwIjoxNzgwMDAzMTQxLCJzdWIiOiJ2aWRlbyIsImFjbCI6eyJwYXRocyI6eyIvc2Vzc2lvbi8qKiI6e319fSwianRpIjoiZDQyZGQwMDktZWQ3MC00ZDQ3LWJkMjAtOTMxNzZhZDU0ZTU2IiwiaWF0IjoxNzc5OTE2NzQxLCJhcHBsaWNhdGlvbl9pZCI6IjgzZTU5OGFhLWQyMjUtNDhiZS04Mjk2LWUxMzFhNjQ4MzljYSJ9.eEMzHa2Spg5x4Bid4NSpeWeJMmoobRpFxcMYIe_cW-aVFBZ3XUx_qdQrddMCbjGDEtwObaNW_kghWvhd6AIdscgVyEoZqMKb68JQ01fhodYiFXsj2a7BcfZ0U6anZvTOIuq9htyrPq6JvMQkrLi9g2wjignV8CLyX31-jLnnSNl451TdgYJ0obtnl2bQGkaQhniGA9XZHh4TJfLXCqe6SOKjFUNph7AIn0MAoazhj5evh7uT2dV6u8JbX9KuSykWVD3NQwl7RzFmYYZmcpu-2sPFZ57blcgzZX4BprXEdzQS_XqzN30tUXY0g3sFa3DsbKtrIFGfrww5FNHx_q5hFw"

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
