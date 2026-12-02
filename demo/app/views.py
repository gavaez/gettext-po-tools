from django.utils.translation import gettext as _, gettext_lazy, ngettext, pgettext

TITLE = gettext_lazy("Welcome to Demo Shop")


def greet(user):
    # Ctrl+Click on the string opens the entry in every catalog, hover shows translations
    return _("Hello, %(name)s!") % {"name": user.name}


def cart_summary(count):
    return ngettext("%(count)d item in your cart", "%(count)d items in your cart", count) % {"count": count}


def menu():
    return [
        pgettext("menu", "Open"),     # message with context
        pgettext("menu", "Settings"),
        _("Log out"),
    ]


def checkout():
    # Weak warning: not translated in German
    return _("Proceed to checkout")


def footer():
    # Weak warning: missing from all catalogs
    return _("All rights reserved")
