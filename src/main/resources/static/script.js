/**
 * Productivity OS - Central Frontend Controller
 */
const API_BASE_URL = 'http://localhost:8080';
const jwt = localStorage.getItem('jwtToken');
// --- 1. Theme Configuration ---
function initTheme() {
    const savedTheme = localStorage.getItem('theme');
    const toggleBtns = document.querySelectorAll('.theme-toggle');
    if (savedTheme === 'dark') {
        document.body.classList.add('dark-mode');
        toggleBtns.forEach(b => b.textContent = '☀️');
    }
    toggleBtns.forEach(btn => {
        btn.addEventListener('click', () => {
            document.body.classList.toggle('dark-mode');
            const isDark = document.body.classList.contains('dark-mode');
            localStorage.setItem('theme', isDark ? 'dark' : 'light');
            toggleBtns.forEach(b => b.textContent = isDark ? '☀️' : '🌙');
        });
    });
}
initTheme();
// ==========================================
// AUTHENTICATION LOGIC (Runs on index.html)
// ==========================================
const loginCard = document.getElementById('loginCard');
const registerCard = document.getElementById('registerCard');
if (loginCard && registerCard) {
    // Reverse Auth Guard: If already authenticated, skip to dashboard
    if (jwt) {
        window.location.href = "home.html";
    }
    const showRegister = document.getElementById('showRegister');
    const showLogin = document.getElementById('showLogin');
    const loginForm = document.getElementById('loginForm');
    const registerForm = document.getElementById('registerForm');
    const regPasswordInput = document.getElementById('regPassword');
    const toggleRegPassword = document.getElementById('toggleRegPassword');
    const strengthBar = document.getElementById('strengthBar');
    function clearAuthMessages() {
        document.getElementById('loginMessage').className = 'msg hidden';
        document.getElementById('regMessage').className = 'msg hidden';
    }
    showRegister.addEventListener('click', (e) => {
        e.preventDefault();
        clearAuthMessages();
        loginCard.classList.add('hidden');
        registerCard.classList.remove('hidden');
    });
    showLogin.addEventListener('click', (e) => {
        e.preventDefault();
        clearAuthMessages();
        registerCard.classList.add('hidden');
        loginCard.classList.remove('hidden');
    });
    document.querySelectorAll('input').forEach(input => {
        input.addEventListener('input', clearAuthMessages);
    });
    // Password Eye Toggle
    toggleRegPassword.addEventListener('click', () => {
        const isPassword = regPasswordInput.getAttribute('type') === 'password';
        regPasswordInput.setAttribute('type', isPassword ? 'text' : 'password');
        toggleRegPassword.textContent = isPassword ? '🙈' : '👁️';
    });
    // Password Strength Evaluator
    const hasUpper = /[A-Z]/;
    const hasLower = /[a-z]/;
    const hasNumber = /[0-9]/;
    const hasSpecial = /[!@#$%^&*(),.?":{}|<>]/;
    regPasswordInput.addEventListener('input', (e) => {
        const val = e.target.value;
        let strength = 0;
        if (val.length >= 8) strength += 25;
        if (hasUpper.test(val) && hasLower.test(val)) strength += 25;
        if (hasNumber.test(val)) strength += 25;
        if (hasSpecial.test(val)) strength += 25;
        strengthBar.style.width = strength + '%';
        if (strength <= 25) strengthBar.style.backgroundColor = '#ef4444';
        else if (strength <= 75) strengthBar.style.backgroundColor = '#f59e0b';
        else strengthBar.style.backgroundColor = '#10b981';
    });
    function showAuthMessage(elementId, text, type) {
        const el = document.getElementById(elementId);
        el.textContent = text;
        el.className = `msg ${type}`;
    }
    // Register Handler
    registerForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        const name = document.getElementById('regName').value.trim();
        const email = document.getElementById('regEmail').value.trim();
        const password = regPasswordInput.value;
        const regBtn = document.getElementById('regBtn');
        if (!email.includes('@')) {
            return showAuthMessage('regMessage', "Please enter a valid email address.", 'error');
        }
        if (password.length < 8 || !hasUpper.test(password) || !hasNumber.test(password) || !hasSpecial.test(password)) {
            return showAuthMessage('regMessage', "Password does not meet complexity requirements.", 'error');
        }
        regBtn.disabled = true;
        regBtn.textContent = "Registering...";
        try {
            const res = await fetch(`${API_BASE_URL}/register`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ name, email, password })
            });
            const data = await res.json();
            if (res.ok && data.message === "Registration Successful") {
                showAuthMessage('regMessage', "Account registered! Switching to login...", 'success');
                setTimeout(() => showLogin.click(), 1600);
            } else {
                showAuthMessage('regMessage', data.message || "Registration failed.", 'error');
            }
        } catch (err) {
            showAuthMessage('regMessage', "Server connection error. Check backend.", 'error');
        } finally {
            regBtn.disabled = false;
            regBtn.textContent = "Register";
        }
    });
    // Login Handler
    loginForm.addEventListener('submit', async (e) => {
        e.preventDefault();
        const email = document.getElementById('loginEmail').value.trim();
        const password = document.getElementById('loginPassword').value;
        const loginBtn = document.getElementById('loginBtn');
        loginBtn.disabled = true;
        loginBtn.textContent = "Logging in...";
        try {
            const res = await fetch(`${API_BASE_URL}/login`, {
                method: 'POST',
                headers: { 'Content-Type': 'application/json' },
                body: JSON.stringify({ email, password })
            });
            const data = await res.json();
            if (res.ok && data.message && data.message !== "fail") {
                localStorage.setItem('jwtToken', data.message);
                window.location.href = "home.html";
            } else {
                showAuthMessage('loginMessage', "Invalid credentials. Please verify.", 'error');
            }
        } catch (err) {
            showAuthMessage('loginMessage', "Server connection error. Check backend.", 'error');
        } finally {
            loginBtn.disabled = false;
            loginBtn.textContent = "Log In";
        }
    });
}
// ==========================================
// DASHBOARD LOGIC (Runs on home.html)
// ==========================================
const taskList = document.getElementById('taskList');
if (taskList) {
    // In-memory cache for fast local filtering
    let allTasks = [];
    // Logout
    document.getElementById('logoutBtn').addEventListener('click', () => {
        localStorage.removeItem('jwtToken');
        window.location.href = "index.html";
    });
    // Modals
    const createModal = document.getElementById('createTaskModal');
    const editModal = document.getElementById('editTaskModal');
    document.getElementById('openCreateModalBtn').addEventListener('click', () => createModal.classList.remove('hidden'));
    document.getElementById('closeCreateModalBtn').addEventListener('click', () => createModal.classList.add('hidden'));
    document.getElementById('closeEditModalBtn').addEventListener('click', () => editModal.classList.add('hidden'));
    // Filter Listeners
    const searchInput = document.getElementById('searchInput');
    const statusFilter = document.getElementById('statusFilter');
    const priorityFilter = document.getElementById('priorityFilter');
    searchInput.addEventListener('input', applyFilters);
    statusFilter.addEventListener('change', applyFilters);
    priorityFilter.addEventListener('change', applyFilters);
    function applyFilters() {
        const query = searchInput.value.toLowerCase().trim();
        const selectedStatus = statusFilter.value;
        const selectedPriority = priorityFilter.value;
        const filtered = allTasks.filter(task => {
            const matchesSearch = (task.title || '').toLowerCase().includes(query) ||
                (task.description || '').toLowerCase().includes(query);
            const matchesStatus = selectedStatus === 'ALL' || (task.status || 'TODO') === selectedStatus;
            const matchesPriority = selectedPriority === 'ALL' || (task.priority || 'MEDIUM') === selectedPriority;
            return matchesSearch && matchesStatus && matchesPriority;
        });
        renderTasks(filtered);
    }
    function renderTasks(tasks) {
        window.dispatchEvent(
            new CustomEvent("nexus:tasks", {
                detail: allTasks.slice()
            })
        );
        taskList.innerHTML = "";
        if (tasks.length === 0) {
            taskList.innerHTML = `<p class="empty-state">No matching tasks found.</p>`;
            return;
        }
        tasks.forEach(task => {
            const card = document.createElement('div');
            const status = task.status || 'TODO';
            card.className = `task-card status-border-${status}`;
            card.id = `task-card-${task.id}`;
            card.dataset.task = JSON.stringify(task);
            card.innerHTML = `
                <div>
                    <div class="task-header">
                        <span class="task-title">${escapeHtml(task.title)}</span>
                        <div class="task-actions">
                            <button class="btn-icon" onclick="openEditModal(${task.id})" title="Edit Task">✏️</button>
                            <button class="btn-icon" onclick="deleteTask(${task.id})" title="Delete Task">🗑️</button>
                        </div>
                    </div>
                    <p class="task-desc">${escapeHtml(task.description || 'No description provided.')}</p>
                </div>
                <div class="task-footer">
                    <span class="badge-priority">${task.priority || 'MEDIUM'}</span>
                    <span class="task-due">Due: ${task.deadline ? task.deadline.split('T')[0] : 'None'}</span>
                </div>
            `;
            taskList.appendChild(card);
        });
    }
    function escapeHtml(text) {
        const div = document.createElement('div');
        div.textContent = text;
        return div.innerHTML;
    }
    // Read: Fetch Tasks
    async function loadTasks() {
        try {
            const res = await fetch(`${API_BASE_URL}/Tasks`, {
                headers: { 'Authorization': `Bearer ${jwt}` }
            });
            if (res.status === 401 || res.status === 403) {
                localStorage.removeItem('jwtToken');
                window.location.href = "index.html";
                return;
            }
            allTasks = await res.json();
            applyFilters();
        } catch (err) {
            taskList.innerHTML = `<p class="empty-state" style="color: var(--danger)">Failed to connect to task service.</p>`;
        }
    }
        window.reloadTasks = loadTasks;
    // Create: POST /Tasks
    document.getElementById('createTaskForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        const payload = {
            title: document.getElementById('createTitle').value.trim(),
            description: document.getElementById('createDescription').value.trim(),
            priority: document.getElementById('createPriority').value,
            deadline: document.getElementById('createDeadline').value || null,
            status: 'TODO'
        };
        try {
            const res = await fetch(`${API_BASE_URL}/Tasks`, {
                method: 'POST',
                headers: {
                    'Content-Type': 'application/json',
                    'Authorization': `Bearer ${jwt}`
                },
                body: JSON.stringify(payload)
            });
            if (res.ok) {
                createModal.classList.add('hidden');
                document.getElementById('createTaskForm').reset();
                loadTasks();
            } else {
                alert("Failed to create task. Check input constraints.");
            }
        } catch (err) {
            console.error("Task creation failed:", err);
        }
    });
    // Edit Modal Open & Form Fill
    window.openEditModal = function (id) {
        const card = document.getElementById(`task-card-${id}`);
        if (!card) return;
        const task = JSON.parse(card.dataset.task);
        document.getElementById('editTaskId').value = task.id;
        document.getElementById('editTitle').value = task.title || '';
        document.getElementById('editDescription').value = task.description || '';
        document.getElementById('editPriority').value = task.priority || 'MEDIUM';
        document.getElementById('editStatus').value = task.status || 'TODO';
        document.getElementById('editDeadline').value = task.deadline ? task.deadline.split('T')[0] : '';
        editModal.classList.remove('hidden');
    };
    // Update: PUT /Tasks/{id}
    document.getElementById('editTaskForm').addEventListener('submit', async (e) => {
        e.preventDefault();
        const id = document.getElementById('editTaskId').value;
        const payload = {
            title: document.getElementById('editTitle').value.trim(),
            description: document.getElementById('editDescription').value.trim(),
            priority: document.getElementById('editPriority').value,
            status: document.getElementById('editStatus').value,
            deadline: document.getElementById('editDeadline').value || null
        };
        try {
            const res = await fetch(`${API_BASE_URL}/Tasks/${id}`, {
                method: 'PUT',
                headers: {
                    'Content-Type': 'application/json',
                    'Authorization': `Bearer ${jwt}`
                },
                body: JSON.stringify(payload)
            });
            if (res.ok) {
                editModal.classList.add('hidden');
                loadTasks();
            } else {
                alert("Failed to update task.");
            }
        } catch (err) {
            console.error("Task update error:", err);
        }
    });
    // Delete: DELETE /Tasks/{id}
    window.deleteTask = async function (id) {
        if (!confirm("Are you sure you want to delete this task?")) return;
        try {
            const res = await fetch(`${API_BASE_URL}/Tasks/${id}`, {
                method: 'DELETE',
                headers: { 'Authorization': `Bearer ${jwt}` }
            });
            if (res.ok) {
                allTasks = allTasks.filter(t => t.id !== id);
                applyFilters();
            } else {
                alert("Failed to delete task.");
            }
        } catch (err) {
            console.error("Delete task error:", err);
        }
    };
    // Initial Load
    loadTasks();
}
// --- AI Assistant client: the model proposes, the user confirms ---
(function () {
    const form = document.getElementById('aiChatForm');
    const box = document.getElementById('aiChatBox');
    const input = document.getElementById('aiPromptInput');
    const toggleBtn = document.getElementById('toggleAiBtn');
    const widget = document.querySelector('.ai-widget');
    if (!form || !box || !input) return;

    if (toggleBtn && widget) {
        toggleBtn.addEventListener('click', (e) => {
            e.stopPropagation();
            widget.classList.toggle('minimized');
            toggleBtn.textContent = widget.classList.contains('minimized') ? '💬' : '✖';
        });
        widget.addEventListener('click', () => {
            if (widget.classList.contains('minimized')) {
                widget.classList.remove('minimized');
                toggleBtn.textContent = '✖';
            }
        });
    }

    // textContent only: model output and task text are never parsed as HTML.
    function addMessage(text, role) {
        const div = document.createElement('div');
        div.className = 'ai-msg ' + role;
        div.textContent = text;
        box.appendChild(div);
        box.scrollTop = box.scrollHeight;
        return div;
    }

    function addMeta(text) {
        const div = document.createElement('div');
        div.className = 'ai-meta';
        div.textContent = text;
        box.appendChild(div);
        box.scrollTop = box.scrollHeight;
    }

    function authHeaders() {
        return { 'Content-Type': 'application/json', 'Authorization': `Bearer ${jwt}` };
    }

    function sessionExpired() {
        localStorage.removeItem('jwtToken');
        window.location.href = 'index.html';
    }

    async function readError(res) {
        const text = await res.text();
        try { return JSON.parse(text).message || text; } catch (e) { return text; }
    }

    function setDisabled(container, disabled) {
        container.querySelectorAll('button').forEach(b => { b.disabled = disabled; });
    }

    async function resolveAction(card, id, verb, buttons) {
        setDisabled(buttons, true);                       // one click, one request
        try {
            const res = await fetch(`${API_BASE_URL}/api/ai/actions/${encodeURIComponent(id)}/${verb}`,
                { method: 'POST', headers: authHeaders() });
            if (res.status === 401 || res.status === 403) return sessionExpired();
            if (res.ok) {
                if (verb === 'confirm') {
                    const result = await res.json();
                    addMessage((result.alreadyConfirmed ? 'Already applied: ' : 'Done: ') + result.summary, 'bot');
                    if (typeof window.reloadTasks === 'function') window.reloadTasks();
                } else {
                    addMessage('Cancelled. Nothing was changed.', 'bot');
                }
                card.remove();
                return;
            }
            if (res.status === 410) { addMessage('That proposal expired. Ask me again.', 'bot'); card.remove(); return; }
            if (res.status === 404) { addMessage('That proposal is no longer available.', 'bot'); card.remove(); return; }
            addMessage('Could not apply it: ' + await readError(res), 'bot');
            setDisabled(buttons, false);                  // the user can still cancel it
        } catch (err) {
            addMessage('Network error. Nothing was changed.', 'bot');
            setDisabled(buttons, false);
        }
    }

    function renderAction(action) {
        const card = document.createElement('div');
        card.className = 'ai-action';
        card.dataset.actionId = action.id;

        const summary = document.createElement('div');
        summary.className = 'ai-action-summary';
        summary.textContent = action.summary;             // written by the server from validated data

        const buttons = document.createElement('div');
        buttons.className = 'ai-action-buttons';
        const confirmBtn = document.createElement('button');
        confirmBtn.type = 'button';
        confirmBtn.className = 'ai-btn confirm';
        confirmBtn.textContent = 'Confirm';
        const cancelBtn = document.createElement('button');
        cancelBtn.type = 'button';
        cancelBtn.className = 'ai-btn cancel';
        cancelBtn.textContent = 'Cancel';
        confirmBtn.addEventListener('click', () => resolveAction(card, action.id, 'confirm', buttons));
        cancelBtn.addEventListener('click', () => resolveAction(card, action.id, 'cancel', buttons));
        buttons.append(confirmBtn, cancelBtn);

        card.append(summary, buttons);
        box.appendChild(card);
        box.scrollTop = box.scrollHeight;
    }

    function renderActions(actions) {
        actions.forEach(a => {
            if (!box.querySelector(`[data-action-id="${a.id}"]`)) renderAction(a);
        });
    }

    async function loadPendingActions() {
        try {
            const res = await fetch(`${API_BASE_URL}/api/ai/actions`, { headers: authHeaders() });
            if (res.ok) renderActions(await res.json());
        } catch (err) { /* the widget still works without it */ }
    }

    form.addEventListener('submit', async (e) => {
        e.preventDefault();
        const prompt = input.value.trim();
        if (!prompt) return;
        addMessage(prompt, 'user');
        input.value = '';
        const submit = form.querySelector('button[type="submit"]');
        submit.disabled = true;
        input.disabled = true;
        const waiting = addMessage('Thinking...', 'bot');
        try {
            const res = await fetch(`${API_BASE_URL}/api/ai/assistant`, {
                method: 'POST', headers: authHeaders(), body: JSON.stringify({ message: prompt })
            });
            waiting.remove();
            if (res.status === 401 || res.status === 403) return sessionExpired();
            if (res.status === 429) {
                addMessage(`You are asking too fast. Try again in ${res.headers.get('Retry-After') || '60'} seconds.`, 'bot');
                return;
            }
            if (res.status === 503) {
                addMessage('The assistant is unavailable right now. Your tasks still work normally.', 'bot');
                return;
            }
            if (res.status === 502) {
                addMessage('The assistant gave an unusable answer. Please rephrase and try again.', 'bot');
                return;
            }
            if (!res.ok) { addMessage('Something went wrong (status ' + res.status + ').', 'bot'); return; }

            const data = await res.json();
            addMessage(data.answer || '[empty answer]', 'bot');
            if (data.degraded) {
                addMeta('Rule-based answer: the AI is offline.');
            } else if (data.toolsUsed && data.toolsUsed.length) {
                addMeta('Looked up: ' + data.toolsUsed.join(', '));
            }
            renderActions(data.pendingActions || []);
        } catch (err) {
            waiting.remove();
            addMessage('Could not reach the server.', 'bot');
        } finally {
            submit.disabled = false;
            input.disabled = false;
            input.focus();
        }
    });

    loadPendingActions();
})();