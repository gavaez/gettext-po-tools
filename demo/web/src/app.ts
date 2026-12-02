import i18n from "./i18n";

const t = (key: string) => i18n.t(key);

export function renderHeader(user: { name: string }): string {
    return `${t("Welcome to Demo Shop")} — ${user.name}`;
}

export function renderCart(): string {
    // Same message as in Python: Find Usages from the .po file shows both
    return t("Proceed to checkout");
}

export const logout = () => i18n.t("Log out");
