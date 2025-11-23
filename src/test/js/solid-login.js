// See: https://communitysolidserver.github.io/CommunitySolidServer/latest/usage/client-credentials/

// All these examples assume the server is running at `http://localhost:3000/`.

import { createDpopHeader, generateDpopKeyPair } from '@inrupt/solid-client-authn-core';

async function getSolidClientCredentials() {
    try {
        // First we request the account API controls to find out where we can log in
        const accountResponse = await fetch('http://localhost:3000/.account/');
        const { controls } = await accountResponse.json();

        // And then we log in to the account API
        const email = process.env.LOCAL_SOLID_USERNAME;
        const password = process.env.LOCAL_SOLID_PASSWORD;

        if (!email || !password) {
            throw new Error('LOCAL_SOLID_USERNAME and LOCAL_SOLID_PASSWORD environment variables must be set');
        }

        const loginResponse = await fetch(controls.password.login, {
            method: 'POST',
            headers: { 'content-type': 'application/json' },
            body: JSON.stringify({ email, password }),
        });
        // This authorization value will be used to authenticate in the next step
        const { authorization } = await loginResponse.json();

        // Now that we are logged in, we need to request the updated controls from the server.
        // These will now have more values than in the previous example.
        const authorizationResponse = await fetch('http://localhost:3000/.account/', {
            headers: { authorization: `CSS-Account-Token ${authorization}` }
        });
        const { controls: controls2 } = await authorizationResponse.json();

        // Here we request the server to generate a token on our account
        const tokenCreationResponse = await fetch(controls2.account.clientCredentials, {
            method: 'POST',
            headers: { authorization: `CSS-Account-Token ${authorization}`, 'content-type': 'application/json' },
            // The name field will be used when generating the ID of your token.
            // The WebID field determines which WebID you will identify as when using the token.
            // Only WebIDs linked to your account can be used.
            body: JSON.stringify({ name: 'my-token', webId: 'http://localhost:3000/martin/profile/card#me' }),
        });

        const result = await tokenCreationResponse.json();
        console.log('Client credentials generated successfully:');
        console.log(JSON.stringify(result, null, 2));

        // These are the identifier and secret of your token.
        // Store the secret somewhere safe as there is no way to request it again from the server!
        // The `resource` value can be used to delete the token at a later point in time.
        const { id, secret, resource } = result;

        // A key pair is needed for encryption.
        // This function from `solid-client-authn` generates such a pair for you.
        const dpopKey = await generateDpopKeyPair();

        // Both the ID and the secret need to be form-encoded.
        const authString = `${encodeURIComponent(id)}:${encodeURIComponent(secret)}`;
        // This URL can be found by looking at the "token_endpoint" field at
        // http://localhost:3000/.well-known/openid-configuration
        // if your server is hosted at http://localhost:3000/.
        const tokenUrl = 'http://localhost:3000/.oidc/token';
        const fetchAccessTokenResponse = await fetch(tokenUrl, {
            method: 'POST',
            headers: {
                // The header needs to be in base64 encoding.
                authorization: `Basic ${Buffer.from(authString).toString('base64')}`,
                'content-type': 'application/x-www-form-urlencoded',
                dpop: await createDpopHeader(tokenUrl, 'POST', dpopKey),
            },
            body: 'grant_type=client_credentials&scope=webid+offline_access+openid',
        });

        console.log(fetchAccessTokenResponse);
        const { access_token } = await fetchAccessTokenResponse.json();
        console.log(access_token);
    } catch (error) {
        console.error('Error generating client credentials:', error.message);
        throw error;
    }
}

// Run the function
getSolidClientCredentials();