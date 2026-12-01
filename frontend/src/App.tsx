import { BrowserRouter, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import './App.css';
import { AuthProvider } from './auth/AuthProvider';
import Layout from './components/Layout';
import LoginPage from './components/LoginPage';
import SettingsPage from './components/SettingsPage';
import AnalyticsPage from './pages/AnalyticsPage';
import HomePage from './pages/HomePage';
import FavouritesPage from './pages/FavouritesPage';
import EditVideoPage from './pages/EditVideoPage';
import NotFoundPage from './pages/NotFoundPage';
import ProfilePage from './pages/ProfilePage';
import SubscriptionsPage from './pages/SubscriptionsPage';
import UploadPage from './pages/UploadPage';
import { ThemeProvider } from './theme/ThemeProvider';
import { I18nProvider } from './i18n/I18nProvider';
import VideoDetailPage from './pages/VideoDetailPage';

// After logging in, go back to the page that sent the user here (e.g. /upload), or home
const LoginRoute = () => {
  const navigate = useNavigate();
  const from = (useLocation().state as { from?: string } | null)?.from ?? '/';
  return <LoginPage onSuccess={() => navigate(from, { replace: true })} />;
};

/**
 * Routes of the app. Kept apart from the router so tests can render them inside a MemoryRouter.
 */
export const AppRoutes = () => (
  <Routes>
    <Route path="/" element={<Layout />}>
      <Route index element={<HomePage />} />
      <Route path="login" element={<LoginRoute />} />
      <Route path="settings" element={<SettingsPage />} />
      <Route path="upload" element={<UploadPage />} />
      <Route path="analytics" element={<AnalyticsPage />} />
      <Route path="favourites" element={<FavouritesPage />} />
      <Route path="subscriptions" element={<SubscriptionsPage />} />
      {/* US-03 */}
      <Route path="profile/:name" element={<ProfilePage />} />
      <Route path="videos/:id" element={<VideoDetailPage />} />
      <Route path="videos/:id/edit" element={<EditVideoPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Route>
  </Routes>
);

/** Root component: providers, layout and the routes of every page. */
function App() {
  return (
    <ThemeProvider>
      <I18nProvider>
        <AuthProvider>
          <BrowserRouter>
            <AppRoutes />
          </BrowserRouter>
        </AuthProvider>
      </I18nProvider>
    </ThemeProvider>
  );
}

export default App;
