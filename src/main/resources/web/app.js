const refresh = document.querySelector('#refresh');
const statusPanel = document.querySelector('#status-panel');

function show(selector, value) {
  document.querySelector(selector).textContent = value;
}

async function check(path) {
  try {
    const response = await fetch(path, { cache: 'no-store', signal: AbortSignal.timeout(5000) });
    return { code: response.status, data: await response.json() };
  } catch {
    return { code: null, data: null };
  }
}

async function refreshChecks() {
  refresh.disabled = true;
  refresh.textContent = 'Checking…';

  try {
    const [health, version] = await Promise.all([check('/health'), check('/version')]);
    show('#health-code', health.code ? 'HTTP ' + health.code : 'Unavailable');
    show('#version-code', version.code ? 'HTTP ' + version.code : 'Unavailable');
    show('#version', version.data?.version ?? '—');
    show('#commit', version.data?.commit ?? '—');
    show('#build', version.data?.build ?? '—');

    if (health.code === 200 && health.data?.status === 'UP') {
      statusPanel.dataset.state = 'healthy';
      show('#status-title', 'Healthy');
      show('#status-message', 'The running service passed its health check.');
    } else if (health.code === 503 && health.data?.status === 'DOWN') {
      statusPanel.dataset.state = 'unhealthy';
      show('#status-title', 'Unhealthy');
      show('#status-message', health.data.reason === 'forced_for_lab'
        ? 'The deployment drill is forcing the health check to fail.'
        : 'The running service failed its health check.');
    } else {
      statusPanel.dataset.state = 'checking';
      show('#status-title', 'Health unavailable');
      show('#status-message', 'Refresh to retry the application health check.');
    }

    show('#checked', 'Last checked ' + new Date().toLocaleTimeString());
  } finally {
    refresh.disabled = false;
    refresh.textContent = 'Refresh checks';
  }
}

refresh.addEventListener('click', refreshChecks);
refreshChecks();
