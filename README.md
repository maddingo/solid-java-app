# Inrupt PodSpace
ID: https://id.inrupt.com/madding
Storage: https://storage.inrupt.com/bb7209b8-eaaf-48f3-b1b1-ebf7dc23ad59/

# My Pod

Credentials: https://server/idp/credentials
Registration: http://localhost:3000/.account/login/password/register/
Account: http://localhost:3000/.account/account/6ec99af2-530c-4bcd-892e-920f99464dc2/
Create Pod: http://localhost:3000/.account/account/6ec99af2-530c-4bcd-892e-920f99464dc2/pod/
Web Id: http://localhost:3000/martin/profile/card#me
Create Token: http://localhost:3000/.account/account/6ec99af2-530c-4bcd-892e-920f99464dc2/client-credentials/

Login:

```shell
curl -iv -X POST -H "Content-Type: application/json" -d "{\"email\": \"$LOCAL_SOLID_USERNAME\", \"password\": \"$LOCAL_SOLID_PASSWORD\"}" http://localhost:3000/.account/
```

# Links

- Configurator: https://communitysolidserver.github.io/configuration-generator/

# Requests

https://communitysolidserver.github.io/CommunitySolidServer/5.x/usage/client-credentials/

```shell
curl -X GET https://goldhahn.info/.oidc/auth?client_id=$MY_SOLID_CLIENT_ID&

```

```shell
curl -X POST https://goldhahn.info/idp/credentials/ -H "Content-Type: application/json" -d "{'email':'$MY_SOLID_USERNAME','password':'$MY_SOLID_PASSWORD'}"
```
