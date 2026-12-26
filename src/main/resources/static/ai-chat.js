// Document chat (streaming). Load after script.js, which defines API_BASE_URL.
(() => {
    const form = document.getElementById("aiDocForm");
    if (!form) return;
    const byId = id => document.getElementById(id);
    const messageInput = byId("aiMessage");
    const documentInput = byId("aiDocumentId");
    const sendButton = byId("aiSendButton");
    const cancelButton = byId("aiCancelButton");
    const retryButton = byId("aiRetryButton");
    const status = byId("aiChatStatus");
    const messages = byId("aiChatMessages");
    let activeController = null;
    let lastRequest = null;

    const tabs = document.querySelectorAll(".ai-tabs button");
    tabs.forEach(tab => tab.addEventListener("click", () => {
        tabs.forEach(t => {
            t.setAttribute("aria-pressed", t === tab);
            byId(t.dataset.panel).hidden = t !== tab;
        });
    }));

    function addMessage(role, text) {
        const element = document.createElement("div");
        element.className = `ai-message ai-message-${role}`;
        element.textContent = text;
        messages.appendChild(element);
        messages.scrollTop = messages.scrollHeight;
        return element;
    }

    function addCitations(container, citations) {
        if (!Array.isArray(citations) || citations.length === 0) return;
        const wrapper = document.createElement("div");
        wrapper.className = "ai-message-citations";
        const heading = document.createElement("strong");
        heading.textContent = "Sources";
        const list = document.createElement("ul");
        for (const c of citations) {
            const item = document.createElement("li");
            const doc = c.documentId ? ` · document ${c.documentId}` : "";
            const chunk = Number.isInteger(c.chunkIndex) ? ` · chunk ${c.chunkIndex}` : "";
            const excerpt = c.excerpt ? ` — ${c.excerpt}` : "";
            item.textContent = `[${c.number}] ${c.title || "Retrieved document"}${doc}${chunk}${excerpt}`;
            list.appendChild(item);
        }
        wrapper.append(heading, list);
        container.appendChild(wrapper);
    }

    function handleBlock(block, onEvent) {
        let name = "message";
        const data = [];
        for (const line of block.split(/\r?\n/)) {
            if (line.startsWith("event:")) name = line.substring(6).trim();
            else if (line.startsWith("data:")) data.push(line.substring(5).trimStart());
        }
        if (data.length) onEvent(name, JSON.parse(data.join("\n")));
    }

    async function consumeSse(response, onEvent) {
        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = "";
        while (true) {
            const { value, done } = await reader.read();
            if (done) break;
            buffer += decoder.decode(value, { stream: true });
            const blocks = buffer.split(/\r?\n\r?\n/);
            buffer = blocks.pop();
            blocks.forEach(block => handleBlock(block, onEvent));
        }
        buffer += decoder.decode();
        if (buffer.trim()) handleBlock(buffer, onEvent);
    }

    function logout() {
        localStorage.removeItem("jwtToken");
        window.location.href = "index.html";
    }

    async function sendRequest(request) {
        const token = localStorage.getItem("jwtToken");
        if (!token) return logout();

        activeController = new AbortController();
        retryButton.hidden = true;
        sendButton.disabled = true;
        cancelButton.disabled = false;
        status.textContent = "Generating…";

        const answer = addMessage("assistant", "");
        let completed = false;
        let failure = null;

        try {
            const response = await fetch(`${API_BASE_URL}/api/ai/stream`, {
                method: "POST",
                headers: {
                    "Authorization": `Bearer ${token}`,
                    "Content-Type": "application/json",
                    "Accept": "text/event-stream"
                },
                body: JSON.stringify(request),
                signal: activeController.signal
            });
            if (response.status === 401) return logout();
            if (!response.ok) throw new Error(`The AI request failed (HTTP ${response.status}).`);

            await consumeSse(response, (name, data) => {
                if (name === "token") {
                    answer.textContent += data.text || "";
                    messages.scrollTop = messages.scrollHeight;
                } else if (name === "citations") {
                    addCitations(answer, data.citations);
                } else if (name === "done") {
                    completed = true;
                } else if (name === "error") {
                    failure = data.message || "The AI request failed.";
                }
            });

            status.textContent = completed ? "Complete"
                : failure || "The connection ended before the answer completed. You can retry.";
            retryButton.hidden = completed;
        } catch (error) {
            if (error.name === "AbortError") {
                status.textContent = "Cancelled. The partial answer is shown above.";
            } else {
                status.textContent = error.message || "Network error.";
                retryButton.hidden = false;
            }
        } finally {
            sendButton.disabled = false;
            cancelButton.disabled = true;
            activeController = null;
        }
    }

    form.addEventListener("submit", event => {
        event.preventDefault();
        const message = messageInput.value.trim();
        if (activeController || !message) return;
        lastRequest = { message, documentId: documentInput.value.trim() || null };
        addMessage("user", message);
        messageInput.value = "";
        sendRequest(lastRequest);
    });
    cancelButton.addEventListener("click", () => activeController?.abort());
    retryButton.addEventListener("click", () => {
        if (lastRequest && !activeController) sendRequest(lastRequest);
    });
})();

