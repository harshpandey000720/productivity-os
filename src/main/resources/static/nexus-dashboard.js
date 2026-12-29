(() => {
    "use strict";

    const byId = id => document.getElementById(id);
    const API_BASE_URL = window.location.origin;
    const token = localStorage.getItem("jwtToken");

    if (!token) {
        window.location.replace("index.html");
        return;
    }

    let tasks = [];
    let activeStream = null;
    let toastTimer = null;

    const actionCards = new Map();

    // --------------------------------------------------
    // Theme
    // --------------------------------------------------

    function setTheme(theme) {
        document.documentElement.dataset.theme = theme;
        localStorage.setItem("theme", theme);

        byId("themeToggle").textContent =
            theme === "dark" ? "☀" : "☾";

        byId("themeToggle").setAttribute(
            "aria-label",
            theme === "dark" ? "Switch to light theme" : "Switch to dark theme"
        );
    }

    setTheme(localStorage.getItem("theme") === "light" ? "light" : "dark");

    byId("themeToggle").addEventListener("click", () => {
        const current = document.documentElement.dataset.theme;
        setTheme(current === "dark" ? "light" : "dark");
    });

    byId("logoutBtn").addEventListener("click", () => {
        activeStream?.abort();
        localStorage.removeItem("jwtToken");
        window.location.href = "index.html";
    });

    // --------------------------------------------------
    // HTTP helpers
    // --------------------------------------------------

    async function request(path, options = {}) {
        const headers = new Headers(options.headers || {});
        headers.set("Authorization", `Bearer ${token}`);

        if (typeof options.body === "string") {
            headers.set("Content-Type", "application/json");
        }

        const response = await fetch(`${API_BASE_URL}${path}`, {
            ...options,
            headers
        });

        if (!response.ok) {
            let message = `Request failed (HTTP ${response.status}).`;

            try {
                const text = await response.text();
                const data = JSON.parse(text);
                if (typeof data.message === "string" && data.message) {
                    message = data.message;
                }
            } catch {
                // Keep the HTTP status message.
            }

            throw new Error(message);
        }

        return response;
    }

    async function api(path, options = {}) {
        const response = await request(path, options);
        const text = await response.text();

        return text ? JSON.parse(text) : null;
    }

    function showToast(message) {
        const toast = byId("toast");
        toast.textContent = message;
        toast.hidden = false;

        clearTimeout(toastTimer);

        toastTimer = setTimeout(() => {
            toast.hidden = true;
        }, 4000);
    }

    function makeElement(tag, className, text) {
        const element = document.createElement(tag);

        if (className) {
            element.className = className;
        }

        if (text !== undefined && text !== null) {
            element.textContent = String(text);
        }

        return element;
    }

    // --------------------------------------------------
    // Dates and dashboard statistics
    // --------------------------------------------------

    function dateKey(date) {
        const year = date.getFullYear();
        const month = String(date.getMonth() + 1).padStart(2, "0");
        const day = String(date.getDate()).padStart(2, "0");

        return `${year}-${month}-${day}`;
    }

    function addDays(date, days) {
        const result = new Date(date);
        result.setDate(result.getDate() + days);
        return result;
    }

    function taskDeadline(task) {
        return task.deadline
            ? String(task.deadline).slice(0, 10)
            : null;
    }

    function formatDate(value) {
        if (!value) return "No deadline";

        const date = new Date(`${value}T12:00:00`);

        if (Number.isNaN(date.getTime())) {
            return value;
        }

        return date.toLocaleDateString(undefined, {
            month: "short",
            day: "numeric",
            year: "numeric"
        });
    }

    function isOpen(task) {
        return (task.status || "TODO") !== "DONE";
    }

    function updateHeader() {
        const now = new Date();
        const hour = now.getHours();

        const greeting = hour < 12
            ? "Good morning"
            : hour < 18
                ? "Good afternoon"
                : "Good evening";

        byId("greeting").textContent = `${greeting} · Your dashboard`;

        byId("dashboardDate").textContent =
            now.toLocaleDateString(undefined, {
                weekday: "short",
                month: "short",
                day: "numeric"
            });
    }

    function updateStatistics() {
        const now = new Date();
        const today = dateKey(now);
        const end = dateKey(addDays(now, 6));

        const open = tasks.filter(isOpen);

        const dueToday = open.filter(task => {
            return taskDeadline(task) === today;
        });

        const upcoming = open
            .filter(task => {
                const deadline = taskDeadline(task);
                return deadline && deadline >= today && deadline <= end;
            })
            .sort((a, b) =>
                taskDeadline(a).localeCompare(taskDeadline(b))
            );

        const overdue = open.filter(task => {
            const deadline = taskDeadline(task);
            return deadline && deadline < today;
        });

        const inProgress = tasks.filter(task => {
            return task.status === "IN_PROGRESS";
        });

        byId("statToday").textContent = dueToday.length;
        byId("statUpcoming").textContent = upcoming.length;
        byId("statProgress").textContent = inProgress.length;
        byId("statOverdue").textContent = overdue.length;

        renderDeadlines(upcoming);
    }

    function renderDeadlines(upcoming) {
        const list = byId("deadlineList");
        list.replaceChildren();

        if (!upcoming.length) {
            list.appendChild(
                makeElement(
                    "p",
                    "muted",
                    "No unfinished tasks due in the next 7 days."
                )
            );

            return;
        }

        upcoming.slice(0, 8).forEach(task => {
            const row = makeElement("div", "deadline-row");
            const title = makeElement(
                "strong",
                "",
                task.title || "Untitled task"
            );

            const date = makeElement(
                "span",
                "deadline-date",
                formatDate(taskDeadline(task))
            );

            row.append(title, date);
            list.appendChild(row);
        });
    }

    // --------------------------------------------------
    // Task rendering
    // --------------------------------------------------

    function displayStatus(status) {
        const names = {
            TODO: "To do",
            IN_PROGRESS: "In progress",
            DONE: "Done"
        };

        return names[status] || status || "To do";
    }

    function renderTasks() {
        const list = byId("taskList");
        const query = byId("searchInput").value.trim().toLowerCase();
        const status = byId("statusFilter").value;
        const priority = byId("priorityFilter").value;

        const filtered = tasks.filter(task => {
            const title = (task.title || "").toLowerCase();
            const description = (task.description || "").toLowerCase();

            const matchesText =
                title.includes(query) || description.includes(query);

            const matchesStatus =
                status === "ALL" || (task.status || "TODO") === status;

            const matchesPriority =
                priority === "ALL" || (task.priority || "MEDIUM") === priority;

            return matchesText && matchesStatus && matchesPriority;
        });

        list.replaceChildren();

        if (!filtered.length) {
            list.appendChild(
                makeElement("p", "empty-state", "No matching tasks found.")
            );

            return;
        }

        filtered.forEach(task => {
            const status = task.status || "TODO";
            const priority = task.priority || "MEDIUM";

            const card = makeElement("article", "task-card");

            if (status === "IN_PROGRESS") {
                card.classList.add("in-progress");
            }

            if (status === "DONE") {
                card.classList.add("done");
            }

            const header = makeElement("div", "task-card-header");
            const title = makeElement(
                "h3",
                "",
                task.title || "Untitled task"
            );

            const actions = makeElement("div", "task-actions");

            const edit = makeElement("button", "subtle-button", "Edit");
            edit.type = "button";
            edit.addEventListener("click", () => openTaskDialog(task));

            const remove = makeElement("button", "danger-button", "Delete");
            remove.type = "button";
            remove.addEventListener("click", () => deleteTask(task.id));

            actions.append(edit, remove);
            header.append(title, actions);

            const description = makeElement(
                "p",
                "task-description",
                task.description || "No description provided."
            );

            const footer = makeElement("div", "task-card-footer");
            const badges = makeElement("div", "task-badges");

            const priorityBadge = makeElement(
                "span",
                `badge ${priority.toLowerCase()}`,
                priority
            );

            const statusBadge = makeElement(
                "span",
                status === "DONE" ? "badge completed" : "badge",
                displayStatus(status)
            );

            badges.append(priorityBadge, statusBadge);

            const deadline = makeElement(
                "span",
                "task-date",
                formatDate(taskDeadline(task))
            );

            footer.append(badges, deadline);
            card.append(header, description, footer);
            list.appendChild(card);
        });
    }

    async function loadTasks() {
        try {
            const result = await api("/Tasks");
            tasks = Array.isArray(result) ? result : [];

            renderTasks();
            updateStatistics();
        } catch (error) {
            byId("taskList").replaceChildren(
                makeElement("p", "empty-state", error.message)
            );

            showToast("Could not load tasks.");
        }
    }

    byId("searchInput").addEventListener("input", renderTasks);
    byId("statusFilter").addEventListener("change", renderTasks);
    byId("priorityFilter").addEventListener("change", renderTasks);

    // --------------------------------------------------
    // Task create, edit and delete
    // --------------------------------------------------

    const taskDialog = byId("taskDialog");
    const taskForm = byId("taskForm");

    function openTaskDialog(task = null) {
        taskForm.reset();

        byId("taskId").value = task?.id ?? "";
        byId("taskTitle").value = task?.title || "";
        byId("taskDescription").value = task?.description || "";
        byId("taskPriority").value = task?.priority || "MEDIUM";
        byId("taskStatus").value = task?.status || "TODO";
        byId("taskDeadline").value = task ? taskDeadline(task) || "" : "";

        byId("taskDialogTitle").textContent =
            task ? "Edit Task" : "New Task";

        byId("taskFormStatus").textContent = "";

        taskDialog.showModal();
        byId("taskTitle").focus();
    }

    byId("openCreateModalBtn").addEventListener("click", () => {
        openTaskDialog();
    });

    byId("closeDialog").addEventListener("click", () => {
        taskDialog.close();
    });

    byId("cancelTask").addEventListener("click", () => {
        taskDialog.close();
    });

    taskForm.addEventListener("submit", async event => {
        event.preventDefault();

        const id = byId("taskId").value;
        const save = byId("saveTask");

        const payload = {
            title: byId("taskTitle").value.trim(),
            description: byId("taskDescription").value.trim(),
            priority: byId("taskPriority").value,
            status: byId("taskStatus").value,
            deadline: byId("taskDeadline").value || null
        };

        if (!payload.title) {
            byId("taskFormStatus").textContent = "Enter a task title.";
            return;
        }

        save.disabled = true;
        byId("taskFormStatus").textContent = "Saving…";

        try {
            await api(id ? `/Tasks/${encodeURIComponent(id)}` : "/Tasks", {
                method: id ? "PUT" : "POST",
                body: JSON.stringify(payload)
            });

            taskDialog.close();

            showToast(id ? "Task updated." : "Task created.");
            await loadTasks();
        } catch (error) {
            byId("taskFormStatus").textContent = error.message;
        } finally {
            save.disabled = false;
        }
    });

    async function deleteTask(id) {
        if (!confirm("Delete this task?")) {
            return;
        }

        try {
            await api(`/Tasks/${encodeURIComponent(id)}`, {
                method: "DELETE"
            });

            showToast("Task deleted.");
            await loadTasks();
        } catch (error) {
            showToast(error.message);
        }
    }

    // --------------------------------------------------
    // Assistant navigation
    // --------------------------------------------------

    function setAssistantTab(tab) {
        const docs = tab === "documents";

        byId("tasksTab").setAttribute("aria-selected", String(!docs));
        byId("docsTab").setAttribute("aria-selected", String(docs));

        byId("taskPanel").hidden = docs;
        byId("docPanel").hidden = !docs;

        if (docs) {
            loadDocuments();
        }
    }

    byId("tasksTab").addEventListener("click", () => {
        setAssistantTab("tasks");
    });

    byId("docsTab").addEventListener("click", () => {
        setAssistantTab("documents");
    });

    document.querySelectorAll("[data-open-panel]").forEach(button => {
        button.addEventListener("click", () => {
            const panel = button.dataset.openPanel;

            setAssistantTab(panel);

            byId("nexusAssistant").scrollIntoView({
                behavior: "smooth",
                block: "start"
            });
        });
    });

    document.querySelectorAll(".sidebar-nav .nav-link").forEach(link => {
        link.addEventListener("click", () => {
            document.querySelectorAll(".sidebar-nav .nav-link")
                .forEach(item => item.classList.remove("active"));

            link.classList.add("active");
        });
    });

    document.addEventListener("keydown", event => {
        if ((event.ctrlKey || event.metaKey) &&
            event.key.toLowerCase() === "k") {

            event.preventDefault();
            byId("searchInput").focus();
            byId("searchInput").select();
        }
    });

    // --------------------------------------------------
    // Task assistant
    // --------------------------------------------------

    function addBubble(container, text, role = "bot") {
        const bubble = makeElement("div", `bubble ${role}`, text);

        container.appendChild(bubble);
        container.scrollTop = container.scrollHeight;

        return bubble;
    }

    function scrollChat(container) {
        container.scrollTop = container.scrollHeight;
    }

    function renderAction(action) {
        if (!action || !action.id || actionCards.has(action.id)) {
            return;
        }

        const chat = byId("taskChat");
        const card = makeElement("div", "action-card");

        const summary = makeElement(
            "strong",
            "",
            action.summary || "Pending task proposal"
        );

        const note = makeElement(
            "span",
            "chat-meta",
            "Confirm to apply this change."
        );

        const buttons = makeElement("div", "button-row");

        const confirmButton = makeElement(
            "button",
            "primary-button",
            "Confirm"
        );

        const cancelButton = makeElement(
            "button",
            "subtle-button",
            "Cancel"
        );

        confirmButton.type = "button";
        cancelButton.type = "button";

        async function resolveAction(verb) {
            confirmButton.disabled = true;
            cancelButton.disabled = true;

            try {
                const result = await api(
                    `/api/ai/actions/${encodeURIComponent(action.id)}/${verb}`,
                    { method: "POST" }
                );

                card.remove();
                actionCards.delete(action.id);

                if (verb === "confirm") {
                    addBubble(
                        chat,
                        result?.summary || "Task change confirmed."
                    );

                    await loadTasks();
                } else {
                    addBubble(chat, "Proposal cancelled.");
                }
            } catch (error) {
                addBubble(chat, error.message);
                confirmButton.disabled = false;
                cancelButton.disabled = false;
            }
        }

        confirmButton.addEventListener("click", () => {
            resolveAction("confirm");
        });

        cancelButton.addEventListener("click", () => {
            resolveAction("cancel");
        });

        buttons.append(confirmButton, cancelButton);
        card.append(summary, note, buttons);

        chat.appendChild(card);
        actionCards.set(action.id, card);

        scrollChat(chat);
    }

    async function loadPendingActions() {
        try {
            const actions = await api("/api/ai/actions");

            if (Array.isArray(actions)) {
                actions.forEach(renderAction);
            }
        } catch {
            // The task assistant can still be used.
        }
    }

    document.querySelectorAll("[data-prompt]").forEach(button => {
        button.addEventListener("click", () => {
            byId("taskPrompt").value = button.dataset.prompt;
            byId("taskPrompt").focus();
        });
    });

    byId("taskChatForm").addEventListener("submit", async event => {
        event.preventDefault();

        const input = byId("taskPrompt");
        const send = byId("taskSend");
        const chat = byId("taskChat");
        const message = input.value.trim();

        if (!message || send.disabled) {
            return;
        }

        addBubble(chat, message, "user");

        input.value = "";
        input.disabled = true;
        send.disabled = true;

        const waiting = addBubble(chat, "Thinking…");

        try {
            const result = await api("/api/ai/assistant", {
                method: "POST",
                body: JSON.stringify({ message })
            });

            waiting.remove();

            addBubble(chat, result.answer || "No answer returned.");

            if (result.degraded) {
                chat.appendChild(
                    makeElement(
                        "div",
                        "chat-meta",
                        "Offline rule-based response."
                    )
                );
            } else if (result.toolsUsed?.length) {
                chat.appendChild(
                    makeElement(
                        "div",
                        "chat-meta",
                        `Tools: ${result.toolsUsed.join(", ")}`
                    )
                );
            }

            if (Array.isArray(result.pendingActions)) {
                result.pendingActions.forEach(renderAction);
            }

            scrollChat(chat);
        } catch (error) {
            waiting.remove();
            addBubble(chat, error.message);
        } finally {
            input.disabled = false;
            send.disabled = false;
            input.focus();
        }
    });

    // --------------------------------------------------
    // Document library
    // --------------------------------------------------

    let documents = [];

    function selectDocument(id) {
        byId("documentSelect").value = id || "";

        document.querySelectorAll(".document-item").forEach(item => {
            item.classList.toggle(
                "selected",
                item.dataset.documentId === id
            );
        });
    }

    function renderDocuments(preferredId = null) {
        const list = byId("documentList");
        const select = byId("documentSelect");

        const previous = preferredId || select.value;

        list.replaceChildren();
        select.replaceChildren(new Option("All my documents", ""));

        documents.forEach(doc => {
            if (doc.status === "READY") {
                select.add(new Option(doc.filename || doc.id, doc.id));
            }

            const button = makeElement("button", "document-item");
            button.type = "button";
            button.dataset.documentId = doc.id;

            const name = makeElement(
                "strong",
                "",
                doc.filename || "Document"
            );

            const meta = makeElement(
                "small",
                "",
                `${doc.status || "Unknown"} · ${doc.chunkCount ?? 0} chunks`
            );

            button.append(name, meta);

            if (doc.status !== "READY") {
                button.disabled = true;
            }

            button.addEventListener("click", () => {
                selectDocument(doc.id);

                byId("uploadStatus").textContent =
                    `Selected ${doc.filename}.`;

                byId("docPrompt").focus();
            });

            list.appendChild(button);
        });

        if (!documents.length) {
            list.appendChild(
                makeElement("p", "muted", "No documents uploaded yet.")
            );
        }

        const exists = documents.some(doc =>
            doc.id === previous && doc.status === "READY"
        );

        selectDocument(exists ? previous : "");
    }

    async function loadDocuments(preferredId = null) {
        try {
            const result = await api("/api/rag/documents");

            documents = Array.isArray(result) ? result : [];
            renderDocuments(preferredId);
        } catch (error) {
            byId("documentList").textContent = error.message;
        }
    }

    byId("documentSelect").addEventListener("change", event => {
        selectDocument(event.target.value);
    });

    byId("uploadForm").addEventListener("submit", async event => {
        event.preventDefault();

        const fileInput = byId("documentFile");
        const file = fileInput.files[0];
        const button = byId("uploadBtn");
        const status = byId("uploadStatus");

        if (!file) {
            status.textContent = "Choose a document first.";
            return;
        }

        if (!/\.(txt|md)$/i.test(file.name)) {
            status.textContent = "Choose a .txt or .md document.";
            return;
        }

        const formData = new FormData();
        formData.append("file", file);

        button.disabled = true;
        status.textContent = "Uploading and indexing document…";

        try {
            const doc = await api("/api/rag/documents", {
                method: "POST",
                body: formData
            });

            status.textContent =
                `${doc.filename} · ${doc.status} · ${doc.chunkCount} chunks`;

            fileInput.value = "";

            await loadDocuments(doc.id);
            showToast("Document uploaded.");
        } catch (error) {
            status.textContent = error.message;
        } finally {
            button.disabled = false;
        }
    });

    // --------------------------------------------------
    // Streaming document assistant
    // --------------------------------------------------

    function addCitations(container, citations) {
        if (!Array.isArray(citations) || !citations.length) {
            return;
        }

        const wrapper = makeElement("div", "citation-list");
        const heading = makeElement("strong", "", "Sources");
        const list = document.createElement("ul");

        citations.forEach(citation => {
            const parts = [];

            if (citation.number !== undefined) {
                parts.push(`[${citation.number}]`);
            }

            parts.push(citation.title || citation.filename || "Document");

            if (Number.isInteger(citation.chunkIndex)) {
                parts.push(`Chunk ${citation.chunkIndex}`);
            }

            const item = makeElement("li", "", parts.join(" · "));

            if (citation.excerpt) {
                item.appendChild(
                    makeElement("p", "muted", citation.excerpt)
                );
            }

            list.appendChild(item);
        });

        wrapper.append(heading, list);
        container.appendChild(wrapper);
    }

    function handleSseBlock(block, onEvent) {
        let eventName = "message";
        const data = [];

        for (const line of block.split(/\r?\n/)) {
            if (line.startsWith("event:")) {
                eventName = line.slice(6).trim();
            } else if (line.startsWith("data:")) {
                data.push(line.slice(5).trimStart());
            }
        }

        if (data.length) {
            onEvent(eventName, JSON.parse(data.join("\n")));
        }
    }

    async function consumeSse(response, onEvent) {
        if (!response.body) {
            throw new Error("Streaming response is unavailable.");
        }

        const reader = response.body.getReader();
        const decoder = new TextDecoder();
        let buffer = "";

        while (true) {
            const { value, done } = await reader.read();

            if (done) {
                break;
            }

            buffer += decoder.decode(value, { stream: true });

            const blocks = buffer.split(/\r?\n\r?\n/);
            buffer = blocks.pop();

            blocks.forEach(block => handleSseBlock(block, onEvent));
        }

        buffer += decoder.decode();

        if (buffer.trim()) {
            handleSseBlock(buffer, onEvent);
        }
    }

    byId("docChatForm").addEventListener("submit", async event => {
        event.preventDefault();

        const input = byId("docPrompt");
        const send = byId("docSend");
        const cancel = byId("docCancel");
        const status = byId("streamStatus");
        const chat = byId("docChat");

        const message = input.value.trim();
        const documentId = byId("documentSelect").value || null;

        if (!message || activeStream) {
            return;
        }

        addBubble(chat, message, "user");

        const answer = addBubble(chat, "");
        const answerText = makeElement("p", "");
        answer.appendChild(answerText);

        input.value = "";
        send.disabled = true;
        cancel.disabled = false;
        status.textContent = "Generating…";

        activeStream = new AbortController();

        let completed = false;
        let failure = null;

        try {
            const response = await request("/api/ai/stream", {
                method: "POST",
                headers: {
                    Accept: "text/event-stream"
                },
                body: JSON.stringify({ message, documentId }),
                signal: activeStream.signal
            });

            await consumeSse(response, (name, data) => {
                if (name === "token") {
                    answerText.textContent += data.text || "";
                } else if (name === "citations") {
                    addCitations(answer, data.citations);
                } else if (name === "done") {
                    completed = true;
                } else if (name === "error") {
                    failure = data.message || "The stream failed.";
                }

                scrollChat(chat);
            });

            status.textContent = completed
                ? "Complete"
                : failure || "The stream ended before completion.";
        } catch (error) {
            if (error.name === "AbortError") {
                status.textContent = "Cancelled.";
            } else {
                status.textContent = error.message;
            }
        } finally {
            send.disabled = false;
            cancel.disabled = true;
            activeStream = null;
        }
    });

    byId("docCancel").addEventListener("click", () => {
        activeStream?.abort();
    });

    // --------------------------------------------------
    // Initial load
    // --------------------------------------------------

    updateHeader();
    loadTasks();
    loadPendingActions();
})();