import {QueryClient, QueryClientProvider} from "@tanstack/react-query";
import {ApiError} from "@/lib/api.ts";
import {ThemeProvider} from "@/app/theme.tsx";
import {RouterProvider} from "@tanstack/react-router";
import {router} from "@/app/router.tsx";

function App() {

    const queryClient = new QueryClient({
        defaultOptions: {
            queries: {
                staleTime: 30_000,
                refetchOnWindowFocus: false,
                retry: (failureCount, error) => !(error instanceof ApiError) && failureCount < 1
            },
        },
    })

    return (
        <ThemeProvider>
            <QueryClientProvider client={queryClient}>
                <RouterProvider router={router}/>
            </QueryClientProvider>
        </ThemeProvider>
    )
}

export default App
