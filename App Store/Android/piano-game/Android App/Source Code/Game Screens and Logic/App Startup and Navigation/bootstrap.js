'use strict';

(async () => {
    const app = document.getElementById('app');
    const status = document.getElementById('bootStatus');





    async function read(path) {
        const response = await fetch(path);
        if (!response.ok) {
            throw new Error('Missing bundled resource: ' + path);
        }
        return response.text();
    }





    function load(path, kind) {
        return new Promise((resolve, reject) => {
            const element = document.createElement(kind === 'style' ? 'link' : 'script');
            element.onload = resolve;
            element.onerror = () => {
                return reject(new Error('Cannot load bundled resource: ' + path));
            };
            if (kind === 'style') {
                element.rel = 'stylesheet';
                element.href = path;
            } else {
                element.src = path;
            }
            document.head.append(element);
        });
    }
    try {
        const bundle = JSON.parse(await read('App Startup and Navigation/bundle.json'));
        const screens = await Promise.all(bundle.screens.map(read));
        app.innerHTML = screens.join('\n');
        await Promise.all(
            bundle.styles.map((path) => {
                return load(path, 'style');
            })
        );
        for (const path of bundle.scripts) {
            await load(path, 'script');
        }
        app.hidden = false;
        status.remove();
        document.documentElement.dataset.ready = 'true';
    } catch (error) {
        status.textContent = 'Couldn’t open Piano Game. Close and reopen the app.';
        document.documentElement.dataset.ready = 'failed';
        console.error(error);
    }
})();
