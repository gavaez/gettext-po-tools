import { t } from "../i18n";

export function Header() {
    return (
        <header>
            <h1>{t("Welcome to Demo Shop")}</h1>
            <button>{t("Log out")}</button>
            {/* Weak warning: missing from all catalogs */}
            <a href="/help">{t("Help center")}</a>
        </header>
    );
}
