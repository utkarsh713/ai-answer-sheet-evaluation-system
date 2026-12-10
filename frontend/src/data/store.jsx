import {
  createContext,
  useContext,
  useEffect,
  useState,
} from 'react';

import { loginApi, apiRequest } from '../api';

const C = createContext(null);

export const useStore = () => useContext(C);

export function StoreProvider({ children }) {
  const [user, setUser] = useState(null);
  const [authReady, setAuthReady] = useState(false);
  const [exams, setExams] = useState([]);
  const [questions, setQuestions] = useState([]);
  const [notifs, setNotifs] = useState([]);

  useEffect(() => {
    let mounted = true;

    const verifySession = async () => {
      const token = sessionStorage.getItem('promote_access_token');

      if (!token) {
        if (mounted) setAuthReady(true);
        return;
      }

      try {
        const account = await apiRequest('/api/v1/auth/me');

        if (mounted) {
          const verifiedUser = {
            ...account,
            role: String(account.role).toLowerCase(),
          };

          sessionStorage.setItem(
            'promote_user',
            JSON.stringify(verifiedUser)
          );

          setUser(verifiedUser);
        }
      } catch (error) {
        sessionStorage.removeItem('promote_access_token');
        sessionStorage.removeItem('promote_user');

        if (mounted) setUser(null);
      } finally {
        if (mounted) setAuthReady(true);
      }
    };

    verifySession();

    return () => {
      mounted = false;
    };
  }, []);

  // Load notifications belonging only to the authenticated user.
  useEffect(() => {
    if (!user?.id) {
      setNotifs([]);
      return;
    }

    let active = true;

    apiRequest('/api/v1/notifications')
      .then((data) => {
        if (active) setNotifs(Array.isArray(data) ? data : []);
      })
      .catch((error) => {
        console.error('Could not load notifications:', error);
        if (active) setNotifs([]);
      });

    return () => {
      active = false;
    };
  }, [user?.id]);

  const role = user?.role || '';

  const login = async (selectedRole, email, password) => {
    const result = await loginApi(email, password);

    const token = result.accessToken || result.access_token;
    const account = result.user;

    if (!token || !account?.role) {
      throw new Error('Invalid login response from server.');
    }

    const actualRole = String(account.role).toLowerCase();

    if (actualRole !== selectedRole.toLowerCase()) {
      throw new Error(
        `This account belongs to the ${actualRole} role. Select the correct role.`
      );
    }

    const verifiedUser = {
      ...account,
      role: actualRole,
    };

    sessionStorage.setItem('promote_access_token', token);
    sessionStorage.setItem('promote_user', JSON.stringify(verifiedUser));

    setNotifs([]);
    setUser(verifiedUser);

    return verifiedUser;
  };

  const logout = async () => {
    try {
      if (sessionStorage.getItem('promote_access_token')) {
        await apiRequest('/api/v1/auth/logout', {
          method: 'POST',
        });
      }
    } catch (error) {
      // Always clear the local session.
    } finally {
      sessionStorage.removeItem('promote_access_token');
      sessionStorage.removeItem('promote_user');

      setNotifs([]);
      setUser(null);
    }
  };

  const refreshNotifications = async () => {
    const data = await apiRequest('/api/v1/notifications');
    setNotifs(Array.isArray(data) ? data : []);
  };

  const markNotificationRead = async (id) => {
    const updated = await apiRequest(
      `/api/v1/notifications/${id}/read`,
      { method: 'PATCH' }
    );

    setNotifs((current) =>
      current.map((item) => item.id === id ? updated : item)
    );

    return updated;
  };

  const markAllNotificationsRead = async () => {
    await apiRequest('/api/v1/notifications/read-all', {
      method: 'POST',
    });

    setNotifs((current) =>
      current.map((item) => ({ ...item, read: true }))
    );
  };

  return (
    <C.Provider
      value={{
        user,
        role,
        authReady,
        login,
        logout,
        exams,
        setExams,
        questions,
        setQuestions,
        notifs,
        setNotifs,
        refreshNotifications,
        markNotificationRead,
        markAllNotificationsRead,
      }}
    >
      {children}
    </C.Provider>
  );
}