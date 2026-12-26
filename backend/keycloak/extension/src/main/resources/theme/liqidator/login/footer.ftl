<#-- Keycloak's place for additions below its own forms. ChooseLoginMethods asks for the button. -->
<#macro content>
  <#if chooseAnotherWay!false>
    <form action="${url.loginAction}" method="post" class="liqidator-back">
      <button class="${properties.kcButtonSecondaryClass!} ${properties.kcButtonBlockClass!}" name="back" value="true" type="submit">${msg("chooseAnotherWay")}</button>
    </form>
  </#if>
</#macro>
