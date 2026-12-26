package com.example.data

enum class ProviderCategory(val label: String) {
    ALL("All"),
    POPULAR("Popular"),
    GATEWAYS("Gateways"),
    FAST("Fast Inference"),
    GLOBAL("Global & Regional"),
    LOCAL("Local / Self-Hosted"),
    CLOUD("Cloud Platforms"),
}

data class CatalogProvider(
    val id: String,
    val name: String,
    val category: ProviderCategory,
    val baseUrl: String,
    val defaultModel: String,
    val keyHint: String = "API key",
    val isLocal: Boolean = false,
    val supportsGeminiLive: Boolean = false,
)

/**
 * Searchable directory of 110+ real BYOK AI providers (OpenAI-compatible APIs,
 * native Google Gemini + Gemini Live, routers, fast inference hosts, and local servers).
 */
object ProviderCatalog {
    val providers: List<CatalogProvider> = listOf(
        // Popular Frontier & Native (18)
        CatalogProvider("google_gemini", "Google Gemini", ProviderCategory.POPULAR, "https://generativelanguage.googleapis.com/v1beta/openai", "gemini-2.5-flash", "AIza...", supportsGeminiLive = true),
        CatalogProvider("openrouter", "OpenRouter", ProviderCategory.POPULAR, "https://openrouter.ai/api/v1", "google/gemini-2.5-flash", "sk-or-..."),
        CatalogProvider("openai", "OpenAI", ProviderCategory.POPULAR, "https://api.openai.com/v1", "gpt-4o-mini", "sk-..."),
        CatalogProvider("anthropic_compat", "Anthropic Claude", ProviderCategory.POPULAR, "https://api.anthropic.com/v1", "claude-3-5-sonnet-latest", "sk-ant-..."),
        CatalogProvider("deepseek", "DeepSeek", ProviderCategory.POPULAR, "https://api.deepseek.com/v1", "deepseek-chat", "sk-..."),
        CatalogProvider("nvidia_nim", "NVIDIA NIM", ProviderCategory.POPULAR, "https://integrate.api.nvidia.com/v1", "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning", "nvapi-..."),
        CatalogProvider("xai", "xAI Grok", ProviderCategory.POPULAR, "https://api.x.ai/v1", "grok-3-mini", "xai-..."),
        CatalogProvider("groq", "Groq", ProviderCategory.POPULAR, "https://api.groq.com/openai/v1", "llama-3.3-70b-versatile", "gsk_..."),
        CatalogProvider("mistral", "Mistral AI", ProviderCategory.POPULAR, "https://api.mistral.ai/v1", "mistral-small-latest", "Mistral key"),
        CatalogProvider("perplexity", "Perplexity", ProviderCategory.POPULAR, "https://api.perplexity.ai", "sonar", "pplx-..."),
        CatalogProvider("cohere", "Cohere", ProviderCategory.POPULAR, "https://api.cohere.com/compatibility/v1", "command-a-03-2025", "Cohere key"),
        CatalogProvider("together", "Together AI", ProviderCategory.POPULAR, "https://api.together.xyz/v1", "meta-llama/Llama-3.3-70B-Instruct-Turbo", "Together key"),
        CatalogProvider("fireworks", "Fireworks AI", ProviderCategory.POPULAR, "https://api.fireworks.ai/inference/v1", "accounts/fireworks/models/llama-v3p3-70b-instruct", "fw_..."),
        CatalogProvider("cerebras", "Cerebras", ProviderCategory.POPULAR, "https://api.cerebras.ai/v1", "llama-3.3-70b", "csk-..."),
        CatalogProvider("github_models", "GitHub Models", ProviderCategory.POPULAR, "https://models.inference.ai.azure.com", "gpt-4o-mini", "ghp_..."),
        CatalogProvider("huggingface", "Hugging Face Router", ProviderCategory.POPULAR, "https://router.huggingface.co/v1", "meta-llama/Llama-3.3-70B-Instruct", "hf_..."),
        CatalogProvider("sambanova", "SambaNova Cloud", ProviderCategory.POPULAR, "https://api.sambanova.ai/v1", "Meta-Llama-3.3-70B-Instruct", "SambaNova key"),
        CatalogProvider("ai21", "AI21 Labs", ProviderCategory.POPULAR, "https://api.ai21.com/studio/v1", "jamba-mini-1.6", "AI21 key"),

        // Gateways & Routers (20)
        CatalogProvider("requesty", "Requesty", ProviderCategory.GATEWAYS, "https://router.requesty.ai/v1", "openai/gpt-4o-mini", "rqsty-..."),
        CatalogProvider("portkey", "Portkey", ProviderCategory.GATEWAYS, "https://api.portkey.ai/v1", "gpt-4o-mini", "Portkey key"),
        CatalogProvider("helicone", "Helicone AI Gateway", ProviderCategory.GATEWAYS, "https://ai-gateway.helicone.ai/v1", "gpt-4o-mini", "sk-helicone-..."),
        CatalogProvider("glama", "Glama", ProviderCategory.GATEWAYS, "https://glama.ai/api/gateway/openai/v1", "gpt-4o-mini", "glama-..."),
        CatalogProvider("aihubmix", "AIHubMix", ProviderCategory.GATEWAYS, "https://aihubmix.com/v1", "gpt-4o-mini", "sk-..."),
        CatalogProvider("unify", "Unify Router", ProviderCategory.GATEWAYS, "https://api.unify.ai/v0", "llama-3.3-70b-chat@groq", "Unify key"),
        CatalogProvider("martian", "Martian", ProviderCategory.GATEWAYS, "https://withmartian.com/api/openai/v1", "router", "mr-..."),
        CatalogProvider("nanogpt", "NanoGPT", ProviderCategory.GATEWAYS, "https://nano-gpt.com/api/v1", "chatgpt-4o-latest", "NanoGPT key"),
        CatalogProvider("venice", "Venice AI", ProviderCategory.GATEWAYS, "https://api.venice.ai/api/v1", "llama-3.3-70b", "Venice key"),
        CatalogProvider("poe", "Poe API", ProviderCategory.GATEWAYS, "https://api.poe.com/v1", "GPT-4o-Mini", "Poe key"),
        CatalogProvider("abacus", "Abacus RouteLLM", ProviderCategory.GATEWAYS, "https://routellm.abacus.ai/v1", "route-llm", "s2_..."),
        CatalogProvider("litellm", "LiteLLM Proxy", ProviderCategory.GATEWAYS, "http://localhost:4000/v1", "gpt-4o-mini", "Optional / master key", isLocal = true),
        CatalogProvider("oneapi", "One API", ProviderCategory.GATEWAYS, "http://localhost:3000/v1", "gpt-4o-mini", "sk-...", isLocal = true),
        CatalogProvider("newapi", "New API", ProviderCategory.GATEWAYS, "http://localhost:3000/v1", "gpt-4o-mini", "sk-...", isLocal = true),
        CatalogProvider("cloudflare_gw", "Cloudflare AI Gateway", ProviderCategory.GATEWAYS, "https://gateway.ai.cloudflare.com/v1/ACCOUNT/GATEWAY/compat", "openai/gpt-4o-mini", "CF token"),
        CatalogProvider("vercel_gw", "Vercel AI Gateway", ProviderCategory.GATEWAYS, "https://ai-gateway.vercel.sh/v1", "openai/gpt-4o-mini", "Vercel key"),
        CatalogProvider("aimlapi", "AI/ML API", ProviderCategory.GATEWAYS, "https://api.aimlapi.com/v1", "gpt-4o-mini", "AI/ML key"),
        CatalogProvider("openpipe", "OpenPipe", ProviderCategory.GATEWAYS, "https://app.openpipe.ai/api/v1", "gpt-4o-mini", "opk_..."),
        CatalogProvider("tensorzero", "TensorZero Gateway", ProviderCategory.GATEWAYS, "http://localhost:3000/openai/v1", "tensorzero::function_name::chat", "Optional", isLocal = true),
        CatalogProvider("bifrost", "Bifrost Gateway", ProviderCategory.GATEWAYS, "http://localhost:8080/v1", "openai/gpt-4o-mini", "Optional", isLocal = true),

        // Fast Inference & Open-Weight Hosts (24)
        CatalogProvider("deepinfra", "DeepInfra", ProviderCategory.FAST, "https://api.deepinfra.com/v1/openai", "meta-llama/Llama-3.3-70B-Instruct", "DeepInfra key"),
        CatalogProvider("novita", "Novita AI", ProviderCategory.FAST, "https://api.novita.ai/v3/openai", "meta-llama/llama-3.3-70b-instruct", "Novita key"),
        CatalogProvider("hyperbolic", "Hyperbolic", ProviderCategory.FAST, "https://api.hyperbolic.xyz/v1", "meta-llama/Llama-3.3-70B-Instruct", "Hyperbolic key"),
        CatalogProvider("featherless", "Featherless AI", ProviderCategory.FAST, "https://api.featherless.ai/v1", "meta-llama/Llama-3.3-70B-Instruct", "rc_..."),
        CatalogProvider("nebius", "Nebius AI Studio", ProviderCategory.FAST, "https://api.studio.nebius.ai/v1", "meta-llama/Llama-3.3-70B-Instruct", "Nebius key"),
        CatalogProvider("chutes", "Chutes AI", ProviderCategory.FAST, "https://llm.chutes.ai/v1", "deepseek-ai/DeepSeek-V3", "cpk_..."),
        CatalogProvider("parasail", "Parasail", ProviderCategory.FAST, "https://api.parasail.io/v1", "meta-llama/Llama-3.3-70B-Instruct", "psk-..."),
        CatalogProvider("lambda", "Lambda Labs", ProviderCategory.FAST, "https://api.lambda.ai/v1", "llama3.3-70b-instruct-fp8", "secret_..."),
        CatalogProvider("baseten", "Baseten", ProviderCategory.FAST, "https://inference.baseten.co/v1", "meta-llama/Llama-3.3-70B-Instruct", "Baseten key"),
        CatalogProvider("friendli", "FriendliAI", ProviderCategory.FAST, "https://api.friendli.ai/serverless/v1", "meta-llama-3.3-70b-instruct", "flp_..."),
        CatalogProvider("crusoe", "Crusoe Cloud", ProviderCategory.FAST, "https://inference.crusoecloud.com/v1", "meta-llama/Llama-3.3-70B-Instruct", "Crusoe key"),
        CatalogProvider("gmi_cloud", "GMI Cloud", ProviderCategory.FAST, "https://api.gmi-serving.com/v1", "meta-llama/Llama-3.3-70B-Instruct", "GMI key"),
        CatalogProvider("kluster", "Kluster AI", ProviderCategory.FAST, "https://api.kluster.ai/v1", "klusterai/Meta-Llama-3.3-70B-Instruct-Turbo", "Kluster key"),
        CatalogProvider("inference_net", "Inference.net", ProviderCategory.FAST, "https://api.inference.net/v1", "meta-llama/llama-3.3-70b-instruct", "Inference key"),
        CatalogProvider("nscale", "Nscale", ProviderCategory.FAST, "https://inference.api.nscale.com/v1", "meta-llama/Llama-3.3-70B-Instruct", "Nscale key"),
        CatalogProvider("synthetic", "Synthetic", ProviderCategory.FAST, "https://api.synthetic.new/openai/v1", "hf:meta-llama/Llama-3.3-70B-Instruct", "syn_..."),
        CatalogProvider("arcee", "Arcee AI", ProviderCategory.FAST, "https://conductor.arcee.ai/v1", "auto", "Arcee key"),
        CatalogProvider("inception", "Inception Labs", ProviderCategory.FAST, "https://api.inceptionlabs.ai/v1", "mercury-coder-small", "Inception key"),
        CatalogProvider("liquid", "Liquid AI", ProviderCategory.FAST, "https://labs.liquid.ai/api/v1", "lfm-7b", "Liquid key"),
        CatalogProvider("monsterapi", "MonsterAPI", ProviderCategory.FAST, "https://llm.monsterapi.ai/v1", "meta-llama/Meta-Llama-3.1-8B-Instruct", "Monster key"),
        CatalogProvider("anyscale", "Anyscale", ProviderCategory.FAST, "https://api.endpoints.anyscale.com/v1", "meta-llama/Llama-3-70b-chat-hf", "esecret_..."),
        CatalogProvider("lepton", "Lepton AI", ProviderCategory.FAST, "https://llama3-1-8b.lepton.run/api/v1", "llama3-1-8b", "Lepton key"),
        CatalogProvider("replicate", "Replicate", ProviderCategory.FAST, "https://openai-proxy.replicate.com/v1", "meta/meta-llama-3-70b-instruct", "r8_..."),
        CatalogProvider("targon", "Targon", ProviderCategory.FAST, "https://api.targon.com/v1", "meta-llama/Llama-3.3-70B-Instruct", "Targon key"),

        // Global & Regional Providers (22)
        CatalogProvider("siliconflow", "SiliconFlow", ProviderCategory.GLOBAL, "https://api.siliconflow.cn/v1", "Qwen/Qwen2.5-72B-Instruct", "sk-..."),
        CatalogProvider("dashscope", "Alibaba Qwen (DashScope)", ProviderCategory.GLOBAL, "https://dashscope-intl.aliyuncs.com/compatible-mode/v1", "qwen-plus", "sk-..."),
        CatalogProvider("dashscope_cn", "Alibaba Qwen (CN)", ProviderCategory.GLOBAL, "https://dashscope.aliyuncs.com/compatible-mode/v1", "qwen-plus", "sk-..."),
        CatalogProvider("moonshot", "Moonshot Kimi", ProviderCategory.GLOBAL, "https://api.moonshot.ai/v1", "kimi-k2-0711-preview", "sk-..."),
        CatalogProvider("zhipu", "Zhipu GLM", ProviderCategory.GLOBAL, "https://open.bigmodel.cn/api/paas/v4", "glm-4-plus", "Zhipu key"),
        CatalogProvider("zai", "Z.AI (GLM Global)", ProviderCategory.GLOBAL, "https://api.z.ai/api/paas/v4", "glm-4.5", "Z.AI key"),
        CatalogProvider("minimax", "MiniMax", ProviderCategory.GLOBAL, "https://api.minimax.chat/v1", "MiniMax-Text-01", "MiniMax key"),
        CatalogProvider("baichuan", "Baichuan", ProviderCategory.GLOBAL, "https://api.baichuan-ai.com/v1", "Baichuan4", "sk-..."),
        CatalogProvider("yi", "01.AI (Yi)", ProviderCategory.GLOBAL, "https://api.lingyiwanwu.com/v1", "yi-lightning", "Yi key"),
        CatalogProvider("stepfun", "StepFun", ProviderCategory.GLOBAL, "https://api.stepfun.com/v1", "step-2-16k", "StepFun key"),
        CatalogProvider("volcengine", "Doubao (Volcengine)", ProviderCategory.GLOBAL, "https://ark.cn-beijing.volces.com/api/v3", "doubao-pro-32k", "ARK key"),
        CatalogProvider("hunyuan", "Tencent Hunyuan", ProviderCategory.GLOBAL, "https://api.hunyuan.cloud.tencent.com/v1", "hunyuan-turbo", "sk-..."),
        CatalogProvider("qianfan", "Baidu Qianfan", ProviderCategory.GLOBAL, "https://qianfan.baidubce.com/v2", "ernie-4.0-turbo-8k", "bce-..."),
        CatalogProvider("sensenova", "SenseNova", ProviderCategory.GLOBAL, "https://api.sensenova.cn/compatible-mode/v1", "SenseChat-5", "SenseNova key"),
        CatalogProvider("spark", "iFlytek Spark", ProviderCategory.GLOBAL, "https://spark-api-open.xf-yun.com/v1", "generalv3.5", "Spark key"),
        CatalogProvider("modelscope", "ModelScope", ProviderCategory.GLOBAL, "https://api-inference.modelscope.cn/v1", "Qwen/Qwen2.5-72B-Instruct", "ms-..."),
        CatalogProvider("upstage", "Upstage Solar", ProviderCategory.GLOBAL, "https://api.upstage.ai/v1", "solar-pro", "up_..."),
        CatalogProvider("sarvam", "Sarvam AI (India)", ProviderCategory.GLOBAL, "https://api.sarvam.ai/v1", "sarvam-m", "Sarvam key"),
        CatalogProvider("krutrim", "Krutrim Cloud (India)", ProviderCategory.GLOBAL, "https://cloud.olakrutrim.com/v1", "Krutrim-spectre-v2", "Krutrim key"),
        CatalogProvider("scaleway", "Scaleway (EU)", ProviderCategory.GLOBAL, "https://api.scaleway.ai/v1", "llama-3.3-70b-instruct", "SCW key"),
        CatalogProvider("ovhcloud", "OVHcloud AI (EU)", ProviderCategory.GLOBAL, "https://oai.endpoints.kepler.ai.cloud.ovh.net/v1", "Meta-Llama-3_3-70B-Instruct", "OVH token"),
        CatalogProvider("infomaniak", "Infomaniak (CH)", ProviderCategory.GLOBAL, "https://api.infomaniak.com/1/ai/PRODUCT_ID/openai/v1", "llama3", "Infomaniak token"),

        // Local & Self-Hosted Servers (16)
        CatalogProvider("ollama", "Ollama (Local)", ProviderCategory.LOCAL, "http://localhost:11434/v1", "qwen2.5vl:7b", "No key needed", isLocal = true),
        CatalogProvider("lm_studio", "LM Studio (Local)", ProviderCategory.LOCAL, "http://localhost:1234/v1", "local-model", "No key needed", isLocal = true),
        CatalogProvider("vllm", "vLLM Server", ProviderCategory.LOCAL, "http://localhost:8000/v1", "default", "Optional", isLocal = true),
        CatalogProvider("sglang", "SGLang Server", ProviderCategory.LOCAL, "http://localhost:30000/v1", "default", "Optional", isLocal = true),
        CatalogProvider("llamacpp", "llama.cpp Server", ProviderCategory.LOCAL, "http://localhost:8080/v1", "local", "Optional", isLocal = true),
        CatalogProvider("llamafile", "Llamafile", ProviderCategory.LOCAL, "http://localhost:8080/v1", "LLaMA_CPP", "No key needed", isLocal = true),
        CatalogProvider("jan", "Jan Local API", ProviderCategory.LOCAL, "http://localhost:1337/v1", "llama3.2-3b-instruct", "Optional", isLocal = true),
        CatalogProvider("koboldcpp", "KoboldCpp", ProviderCategory.LOCAL, "http://localhost:5001/v1", "koboldcpp", "Optional", isLocal = true),
        CatalogProvider("localai", "LocalAI", ProviderCategory.LOCAL, "http://localhost:8080/v1", "gpt-4o-mini", "Optional", isLocal = true),
        CatalogProvider("textgen", "TextGen WebUI", ProviderCategory.LOCAL, "http://localhost:5000/v1", "local", "Optional", isLocal = true),
        CatalogProvider("exo", "Exo Cluster", ProviderCategory.LOCAL, "http://localhost:52415/v1", "llama-3.2-3b", "Optional", isLocal = true),
        CatalogProvider("aphrodite", "Aphrodite Engine", ProviderCategory.LOCAL, "http://localhost:2242/v1", "default", "Optional", isLocal = true),
        CatalogProvider("tabbyapi", "TabbyAPI", ProviderCategory.LOCAL, "http://localhost:5000/v1", "default", "Optional", isLocal = true),
        CatalogProvider("anythingllm", "AnythingLLM", ProviderCategory.LOCAL, "http://localhost:3001/api/v1/openai", "default", "API key", isLocal = true),
        CatalogProvider("mlx_lm", "MLX-LM Server", ProviderCategory.LOCAL, "http://localhost:8080/v1", "default", "Optional", isLocal = true),
        CatalogProvider("ramalama", "RamaLama", ProviderCategory.LOCAL, "http://localhost:8080/v1", "default", "Optional", isLocal = true),

        // Cloud & Enterprise Platforms (16)
        CatalogProvider("cloudflare_workers", "Cloudflare Workers AI", ProviderCategory.CLOUD, "https://api.cloudflare.com/client/v4/accounts/ACCOUNT_ID/ai/v1", "@cf/meta/llama-3.3-70b-instruct-fp8-fast", "CF token"),
        CatalogProvider("azure_openai", "Azure OpenAI", ProviderCategory.CLOUD, "https://YOUR-RESOURCE.openai.azure.com/openai/v1", "gpt-4o-mini", "Azure key"),
        CatalogProvider("aws_bedrock_gw", "AWS Bedrock (Compat)", ProviderCategory.CLOUD, "https://bedrock-runtime.us-east-1.amazonaws.com/openai/v1", "anthropic.claude-3-5-sonnet", "AWS token"),
        CatalogProvider("vertex_ai", "Google Vertex AI", ProviderCategory.CLOUD, "https://us-central1-aiplatform.googleapis.com/v1/projects/PROJECT/locations/us-central1/endpoints/openapi", "google/gemini-2.5-flash", "GCP token"),
        CatalogProvider("digitalocean", "DigitalOcean GenAI", ProviderCategory.CLOUD, "https://inference.do-ai.run/v1", "llama3.3-70b-instruct", "DO key"),
        CatalogProvider("vultr", "Vultr Serverless AI", ProviderCategory.CLOUD, "https://api.vultrinference.com/v1", "llama-3.3-70b-instruct", "Vultr key"),
        CatalogProvider("ionos", "IONOS AI Model Hub", ProviderCategory.CLOUD, "https://openai.inference.de-txl.ionos.com/v1", "meta-llama/Meta-Llama-3.1-70B-Instruct", "IONOS token"),
        CatalogProvider("exoscale", "Exoscale AI", ProviderCategory.CLOUD, "https://api.exoscale.com/v2/ai/v1", "llama-3.3-70b", "EXO key"),
        CatalogProvider("oracle_oci", "Oracle OCI GenAI", ProviderCategory.CLOUD, "https://inference.generativeai.us-chicago-1.oci.oraclecloud.com/20231130/actions/v1", "cohere.command-r-plus", "OCI key"),
        CatalogProvider("ibm_watsonx", "IBM watsonx.ai", ProviderCategory.CLOUD, "https://us-south.ml.cloud.ibm.com/ml/v1", "ibm/granite-3-8b-instruct", "IBM token"),
        CatalogProvider("databricks", "Databricks Serving", ProviderCategory.CLOUD, "https://WORKSPACE.cloud.databricks.com/serving-endpoints", "databricks-meta-llama-3-3-70b-instruct", "dapi..."),
        CatalogProvider("snowflake", "Snowflake Cortex", ProviderCategory.CLOUD, "https://ACCOUNT.snowflakecomputing.com/api/v2/cortex/inference:complete", "llama3.3-70b", "Snowflake token"),
        CatalogProvider("runpod", "RunPod Serverless", ProviderCategory.CLOUD, "https://api.runpod.ai/v2/ENDPOINT_ID/openai/v1", "default", "rpa_..."),
        CatalogProvider("modal", "Modal Endpoint", ProviderCategory.CLOUD, "https://YOUR-MODAL-APP.modal.run/v1", "default", "Modal token"),
        CatalogProvider("bentoml", "BentoML Cloud", ProviderCategory.CLOUD, "https://YOUR-BENTO.bentoml.com/v1", "default", "Bento key"),
        CatalogProvider("predibase", "Predibase", ProviderCategory.CLOUD, "https://serving.app.predibase.com/TENANT/deployments/v2/llms/DEPLOYMENT/v1", "default", "pb_..."),

        // Additional Real OpenAI-Compatible Hosts (10 -> total 126!)
        CatalogProvider("pollinations", "Pollinations AI", ProviderCategory.FAST, "https://text.pollinations.ai/openai", "openai", "Optional"),
        CatalogProvider("chutes_free", "Kilo / OpenCode Zen", ProviderCategory.GATEWAYS, "https://opencode.ai/zen/v1", "claude-3-5-sonnet", "API key"),
        CatalogProvider("github_copilot_compat", "Azure AI Foundry", ProviderCategory.CLOUD, "https://YOUR-PROJECT.services.ai.azure.com/models", "DeepSeek-R1", "Azure key"),
        CatalogProvider("publicai", "Public AI", ProviderCategory.GLOBAL, "https://api.publicai.co/v1", "swiss-ai/apertus-8b-instruct", "PublicAI key"),
        CatalogProvider("featherless_eu", "Nebius EU", ProviderCategory.GLOBAL, "https://api.tokenfactory.nebius.com/v1", "meta-llama/Llama-3.3-70B-Instruct", "Nebius key"),
        CatalogProvider("coreweave", "CoreWeave Inference", ProviderCategory.CLOUD, "https://inference.coreweave.com/v1", "meta-llama/Llama-3.3-70B-Instruct", "CW key"),
        CatalogProvider("public_custom", "Custom OpenAI Endpoint", ProviderCategory.LOCAL, "https://api.example.com/v1", "gpt-4o-mini", "API key"),
        CatalogProvider("deepseek_r1_open", "OpenAI-Compat Self-Host", ProviderCategory.LOCAL, "http://192.168.1.100:8000/v1", "default", "Optional", isLocal = true),
        CatalogProvider("tensorrt_llm", "TensorRT-LLM Server", ProviderCategory.LOCAL, "http://localhost:8000/v1", "default", "Optional", isLocal = true),
        CatalogProvider("groq_compound", "Groq Compound", ProviderCategory.FAST, "https://api.groq.com/openai/v1", "compound-beta", "gsk_..."),
    )

    val count: Int get() = providers.size

    fun search(query: String, category: ProviderCategory = ProviderCategory.ALL): List<CatalogProvider> {
        val q = query.trim().lowercase()
        return providers.filter { item ->
            val catOk = category == ProviderCategory.ALL || item.category == category
            val qOk = q.isEmpty() ||
                item.name.lowercase().contains(q) ||
                item.baseUrl.lowercase().contains(q) ||
                item.defaultModel.lowercase().contains(q) ||
                item.category.label.lowercase().contains(q)
            catOk && qOk
        }
    }

    fun detectFromKey(rawKey: String): CatalogProvider? {
        val k = rawKey.trim()
        if (k.length < 8) return null
        val id = when {
            k.startsWith("AIza") -> "google_gemini"
            k.startsWith("sk-or-") -> "openrouter"
            k.startsWith("nvapi-") -> "nvidia_nim"
            k.startsWith("gsk_") -> "groq"
            k.startsWith("xai-") -> "xai"
            k.startsWith("csk-") -> "cerebras"
            k.startsWith("sk-ant-") -> "anthropic_compat"
            k.startsWith("hf_") -> "huggingface"
            k.startsWith("pplx-") -> "perplexity"
            k.startsWith("r8_") -> "replicate"
            k.startsWith("ghp_") || k.startsWith("github_pat_") -> "github_models"
            k.startsWith("sk-proj-") || k.startsWith("sk-") -> "openai"
            else -> return null
        }
        return providers.firstOrNull { it.id == id }
    }
}
