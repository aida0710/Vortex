import { useEffect, useState } from 'react';
import { fetchSessionUser } from '../api/client';
import type { User } from '../api/types';

export type SessionState =
  | { status: 'loading' }
  | { status: 'loggedOut' }
  | { status: 'loggedIn'; user: User }
  | { status: 'error'; message: string };

/** ページを開いたときに、ログイン中かどうかをサーバーに確かめる */
export function useSessionUser(): SessionState {
  const [state, setState] = useState<SessionState>({ status: 'loading' });

  useEffect(() => {
    fetchSessionUser()
      .then((user) => setState(user ? { status: 'loggedIn', user } : { status: 'loggedOut' }))
      .catch((error: unknown) => setState({ status: 'error', message: String(error) }));
  }, []);

  return state;
}
