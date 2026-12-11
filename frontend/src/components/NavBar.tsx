import { useState } from 'react';
import { useAuth } from '../auth/authContext';
import { useTranslation } from '../i18n/i18nContext';
import LanguageMenu from './LanguageMenu';
import ThemeMenu from './ThemeMenu';
import './NavBar.css';

type Props = {
  onHome: () => void;
  onLogin: () => void;
  onSettings: () => void;
  onUpload: () => void;
  /** US-11: "Analytics" item of the user menu */
  onAnalytics?: () => void;
  /** US-03: opens the profile of the logged-in user */
  onProfile?: (username: string) => void;
  /** US-12: opens the favourite videos of the user */
  onFavourites?: () => void;
  /** US-13: opens the videos of the channels the user is subscribed to */
  onSubscriptions?: () => void;
  /** Hidden while the login page is already open */
  showLogin?: boolean;
};

/** Top bar: logo, search, upload, theme and language menus, and the user menu or the login link. */
const NavBar = ({
  onHome,
  onLogin,
  onSettings,
  onUpload,
  onFavourites,
  onSubscriptions,
  onAnalytics = () => {},
  onProfile,
  showLogin = true,
}: Props) => {
  const { user, logout } = useAuth();
  const { t } = useTranslation();
  const [menuOpen, setMenuOpen] = useState(false);

  const handleFavourites = () => {
    setMenuOpen(false);
    onFavourites?.();
  };

  const handleSubscriptions = () => {
    setMenuOpen(false);
    onSubscriptions?.();
  };

  const handleProfile = (username: string) => {
    setMenuOpen(false);
    onProfile?.(username);
  };

  const handleAnalytics = () => {
    setMenuOpen(false);
    onAnalytics();
  };

  const handleLogout = async () => {
    setMenuOpen(false);
    await logout();
    onHome();
  };

  return (
    <nav className="pt-navbar">
      <button type="button" className="pt-brand" aria-label="ProTube" onClick={onHome}>
        <img src="/protube-logo-mark.svg" alt="" />
        <span className="pt-brand-name">
          Pro<span className="pt-brand-accent">Tube</span>
        </span>
      </button>

      <div className="pt-nav-actions">
        <button type="button" className="pt-create-btn" onClick={onUpload}>
          <svg viewBox="0 0 24 24" width="20" height="20" aria-hidden="true">
            <path fill="currentColor" d="M19 11h-6V5h-2v6H5v2h6v6h2v-6h6z" />
          </svg>
          <span className="pt-create-label">{t('nav.create')}</span>
        </button>
        <LanguageMenu />
        <ThemeMenu />
        <button
          type="button"
          className="pt-icon-btn"
          aria-label={t('nav.settings')}
          title={t('nav.settings')}
          onClick={onSettings}
        >
          <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true">
            <path
              fill="currentColor"
              d="M19.14 12.94a7.4 7.4 0 0 0 .06-.94 7.4 7.4 0 0 0-.06-.94l2.03-1.58a.5.5 0 0 0 .12-.64l-1.92-3.32a.5.5 0 0 0-.6-.22l-2.39.96a7 7 0 0 0-1.63-.94l-.36-2.54a.5.5 0 0 0-.5-.42h-3.84a.5.5 0 0 0-.5.42l-.36 2.54a7 7 0 0 0-1.63.94l-2.39-.96a.5.5 0 0 0-.6.22L2.65 8.84a.5.5 0 0 0 .12.64l2.03 1.58a7.4 7.4 0 0 0 0 1.88l-2.03 1.58a.5.5 0 0 0-.12.64l1.92 3.32a.5.5 0 0 0 .6.22l2.39-.96c.5.39 1.05.7 1.63.94l.36 2.54a.5.5 0 0 0 .5.42h3.84a.5.5 0 0 0 .5-.42l.36-2.54a7 7 0 0 0 1.63-.94l2.39.96a.5.5 0 0 0 .6-.22l1.92-3.32a.5.5 0 0 0-.12-.64zM12 15.5a3.5 3.5 0 1 1 0-7 3.5 3.5 0 0 1 0 7z"
            />
          </svg>
        </button>

        {user ? (
          <div className="pt-user">
            <button
              type="button"
              className="pt-avatar"
              aria-label={t('nav.userMenu', { username: user.username })}
              aria-expanded={menuOpen}
              onClick={() => setMenuOpen((open) => !open)}
            >
              {user.username.charAt(0).toUpperCase()}
            </button>
            {menuOpen && (
              <ul className="pt-menu">
                <li className="pt-menu-header">
                  <strong>{user.username}</strong>
                  <small>{user.email}</small>
                </li>
                {onProfile && (
                  <li>
                    <button type="button" className="pt-menu-item" onClick={() => handleProfile(user.username)}>
                      {t('profile.menuProfile')}
                    </button>
                  </li>
                )}
                {onFavourites && (
                  <li>
                    <button type="button" className="pt-menu-item" onClick={handleFavourites}>
                      {t('nav.favourites')}
                    </button>
                  </li>
                )}
                {onSubscriptions && (
                  <li>
                    <button type="button" className="pt-menu-item" onClick={handleSubscriptions}>
                      {t('nav.subscriptions')}
                    </button>
                  </li>
                )}
                <li>
                  <button type="button" className="pt-menu-item" onClick={handleAnalytics}>
                    {t('nav.analytics')}
                  </button>
                </li>
                <li>
                  <button type="button" className="pt-menu-item" onClick={handleLogout}>
                    {t('nav.logout')}
                  </button>
                </li>
              </ul>
            )}
          </div>
        ) : (
          showLogin && (
            <button type="button" className="pt-login-btn" onClick={onLogin}>
              {t('nav.login')}
            </button>
          )
        )}
      </div>
    </nav>
  );
};

export default NavBar;
